package dev.photopack;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/** One render-thread-owned texture, shared by the picker and the world render. */
final class PhotoTexture implements AutoCloseable {
    private static long nextId;
    private final TextureManager manager;
    private final DynamicTexture texture;
    private final ResourceLocation location;
    private final int width;
    private final int height;
    private int sourceFramebuffer;
    private int attachedTexture = -1;
    private boolean closed;

    PhotoTexture(PhotoFiles.Decoded image) {
        RenderSystem.assertOnRenderThread();
        width = image.textureWidth();
        height = image.textureHeight();
        manager = Minecraft.getInstance().getTextureManager();
        location = ResourceLocation.fromNamespaceAndPath(PhotoPackClient.ID, "image/" + (++nextId));
        NativeImage copy = new NativeImage(width, height, false);
        DynamicTexture dynamic = null;
        try {
            int[] abgr = image.abgr();
            for (int y = 0, at = 0; y < height; y++) {
                for (int x = 0; x < width; x++) copy.setPixelRGBA(x, y, abgr[at++]);
            }
            dynamic = new DynamicTexture(copy);
            dynamic.setFilter(true, false);
            manager.register(location, dynamic);
        } catch (RuntimeException | Error failure) {
            if (dynamic == null) copy.close();
            else dynamic.close();
            throw failure;
        }
        texture = dynamic;
    }

    ResourceLocation location() { return location; }
    int width() { return width; }
    int height() { return height; }

    void blitInto(RenderTarget target, PhotoMode mode) {
        RenderSystem.assertOnRenderThread();
        if (closed || target.frameBufferId <= 0) return;
        PhotoPlacement box = PhotoPlacement.forTarget(target.width, target.height, width, height, mode);
        if (box.width() < 1 || box.height() < 1) return;

        // No OpenGL shader, depth, blend, texture-unit or projection state is changed.
        // Restore the exact original read/draw bindings, which may differ under a shader pack.
        int textureId = texture.getId();
        int oldRead = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int oldDraw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        boolean scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        try {
            if (sourceFramebuffer == 0) sourceFramebuffer = GlStateManager.glGenFramebuffers();
            if (sourceFramebuffer == 0) throw new IllegalStateException("Could not allocate image framebuffer");
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, sourceFramebuffer);
            if (attachedTexture != textureId) {
                GlStateManager._glFramebufferTexture2D(GL30.GL_READ_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0,
                        GL11.GL_TEXTURE_2D, textureId, 0);
                GL11.glReadBuffer(GL30.GL_COLOR_ATTACHMENT0);
                if (GlStateManager.glCheckFramebufferStatus(GL30.GL_READ_FRAMEBUFFER) != GL30.GL_FRAMEBUFFER_COMPLETE) {
                    throw new IllegalStateException("Incomplete image framebuffer");
                }
                attachedTexture = textureId;
            }
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, target.frameBufferId);
            if (scissor) GlStateManager._disableScissorTest();
            int bottom = target.height - box.top() - box.height();
            // NativeImage's first (top) row is uploaded at texture y=0. Flip once on blit.
            // Rectangles larger than the target are clipped by OpenGL, which is what center-cropping needs.
            GlStateManager._glBlitFrameBuffer(0, height, width, 0,
                    box.left(), bottom, box.left() + box.width(), bottom + box.height(),
                    GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR);
        } finally {
            if (scissor) GlStateManager._enableScissorTest();
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, oldRead);
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, oldDraw);
        }
    }

    @Override
    public void close() {
        RenderSystem.assertOnRenderThread();
        if (closed) return;
        closed = true;
        if (sourceFramebuffer != 0) GlStateManager._glDeleteFramebuffers(sourceFramebuffer);
        manager.release(location);
    }
}
