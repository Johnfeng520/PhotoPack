package dev.photopack;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.logging.LogUtils;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;

import java.nio.file.Path;

@Mod(value = PhotoPackClient.ID, dist = Dist.CLIENT)
public final class PhotoPackClient {
    public static final String ID = "photopack";
    static final Logger LOGGER = LogUtils.getLogger();
    private static final KeyMapping PICKER = new KeyMapping("key.photopack.picker", KeyConflictContext.IN_GAME,
            KeyModifier.ALT, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_P, "key.categories.photopack");
    private static PhotoTexture lens;

    public PhotoPackClient(IEventBus modBus) {
        modBus.addListener(PhotoPackClient::registerKeys);
        NeoForge.EVENT_BUS.addListener(PhotoPackClient::tick);
        NeoForge.EVENT_BUS.addListener(PhotoPackClient::onLogout);
    }

    private static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(PICKER);
    }

    private static void tick(ClientTickEvent.Post event) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null) clearLens();
        while (PICKER.consumeClick()) {
            if (client.level == null || client.player == null || client.screen != null) continue;
            if (lens == null) {
                Path folder = client.gameDirectory.toPath().resolve(PhotoFiles.DIRECTORY);
                client.setScreen(new PhotoPickerScreen(folder));
            } else {
                clearLens();
                client.player.displayClientMessage(Component.translatable("message.photopack.hidden"), true);
            }
        }
    }

    private static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        Minecraft.getInstance().execute(PhotoPackClient::clearLens);
    }

    static void show(PhotoTexture texture, String fileName) {
        Minecraft client = Minecraft.getInstance();
        clearLens();
        lens = texture;
        client.setScreen(null);
        if (client.player != null) {
            client.player.displayClientMessage(Component.translatable("message.photopack.shown",
                    Component.literal(fileName), PICKER.getTranslatedKeyMessage()), true);
        }
    }

    static void clearLens() {
        PhotoTexture old = lens;
        lens = null;
        if (old != null) old.close();
    }

    // A late WORLD render, not HUD rendering. Exposure can render it into a different main target.
    public static void renderLens() {
        if (lens == null) return;
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null) return;
        try {
            lens.blitInto(client.getMainRenderTarget());
        } catch (RuntimeException failure) {
            LOGGER.warn("Could not render the PhotoPack lens image", failure);
            clearLens();
            client.player.displayClientMessage(Component.translatable("message.photopack.render_error"), true);
        }
    }
}
