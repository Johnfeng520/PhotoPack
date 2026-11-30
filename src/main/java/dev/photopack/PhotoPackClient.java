package dev.photopack;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.logging.LogUtils;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.file.Path;

@Mod(value = PhotoPackClient.ID, dist = Dist.CLIENT)
public final class PhotoPackClient {
    public static final String ID = "photopack";
    static final Logger LOGGER = LogUtils.getLogger();
    private static final KeyMapping PICKER = new KeyMapping("key.photopack.picker", KeyConflictContext.IN_GAME,
            KeyModifier.ALT, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_P, "key.categories.photopack");
    private static final ModConfigSpec CLIENT_CONFIG;
    private static final ModConfigSpec.EnumValue<PhotoMode> PREFERRED_MODE;
    private static Lens lens;

    static {
        var builder = new ModConfigSpec.Builder();
        PREFERRED_MODE = builder.comment("Framing used by default in the PhotoPack image picker.")
                .defineEnum("photoMode", PhotoMode.POLAROID);
        CLIENT_CONFIG = builder.build();
    }

    public PhotoPackClient(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, CLIENT_CONFIG);
        modBus.addListener(PhotoPackClient::onClientSetup);
        modBus.addListener(PhotoPackClient::registerKeys);
        NeoForge.EVENT_BUS.addListener(PhotoPackClient::tick);
        NeoForge.EVENT_BUS.addListener(PhotoPackClient::onLogout);
    }

    private static Path photoDirectory() {
        return FMLPaths.GAMEDIR.get().resolve(PhotoFiles.DIRECTORY);
    }

    private static void onClientSetup(FMLClientSetupEvent event) {
        Path folder = photoDirectory();
        try {
            PhotoFiles.ensureDirectory(folder);
        } catch (IOException | SecurityException failure) {
            LOGGER.warn("Could not create the PhotoPack directory at {}", folder, failure);
        }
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
                client.setScreen(new PhotoPickerScreen(photoDirectory()));
            } else {
                clearLens();
                client.player.displayClientMessage(Component.translatable("message.photopack.hidden"), true);
            }
        }
    }

    private static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        Minecraft.getInstance().execute(PhotoPackClient::clearLens);
    }

    static PhotoMode preferredMode() {
        return PREFERRED_MODE.get();
    }

    static void rememberMode(PhotoMode mode) {
        try {
            PREFERRED_MODE.set(mode);
            PREFERRED_MODE.save();
        } catch (RuntimeException failure) {
            LOGGER.warn("Could not save the PhotoPack camera mode", failure);
        }
    }

    static void show(PhotoTexture texture, String fileName, PhotoMode mode) {
        Minecraft client = Minecraft.getInstance();
        clearLens();
        lens = new Lens(texture, mode);
        client.setScreen(null);
        if (client.player != null) {
            client.player.displayClientMessage(Component.translatable("message.photopack.shown",
                    Component.translatable(mode.translationKey()), Component.literal(fileName),
                    PICKER.getTranslatedKeyMessage()), true);
        }
    }

    static void clearLens() {
        Lens old = lens;
        lens = null;
        if (old != null) old.texture().close();
    }

    // A late WORLD render, not HUD rendering. Exposure can render it into a different main target.
    public static void renderLens() {
        Lens current = lens;
        if (current == null) return;
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null) return;
        try {
            current.texture().blitInto(client.getMainRenderTarget(), current.mode());
        } catch (RuntimeException failure) {
            LOGGER.warn("Could not render the PhotoPack lens image", failure);
            clearLens();
            client.player.displayClientMessage(Component.translatable("message.photopack.render_error"), true);
        }
    }

    private record Lens(PhotoTexture texture, PhotoMode mode) {}
}
