package dev.photopack;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Small, keyboard-accessible file picker; only the selected file is decoded. */
final class PhotoPickerScreen extends Screen {
    private static final int ROW_HEIGHT = 22;
    private static final int MUTED = 0xb5b9c3;
    private static final int BORDER = 0xff3a4356;
    private static final ThreadPoolExecutor DECODER = new ThreadPoolExecutor(0, 1, 10, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(2), task -> {
                Thread thread = new Thread(task, "PhotoPack image decoder");
                thread.setDaemon(true);
                return thread;
            });

    private final Path folder;
    private PhotoMode mode;
    private List<Path> files = List.of();
    private boolean scanned;
    private boolean folderError;
    private int page;
    private int rows = 1;
    private Path selected;
    private volatile long request;
    private PhotoTexture preview;
    private int sourceWidth, sourceHeight;
    private Component note = text("no_selection");
    private Button show;
    private int left, top, right, bottom, listWidth, listTop, pageY, modeLeft;

    PhotoPickerScreen(Path folder) {
        super(text("title"));
        this.folder = folder;
        this.mode = PhotoPackClient.preferredMode();
    }

    @Override
    protected void init() {
        if (!scanned) scan();
        int panelWidth = Math.min(width - 12, 520);
        int panelHeight = Math.min(height - 12, 328);
        left = (width - panelWidth) / 2;
        right = left + panelWidth;
        top = (height - panelHeight) / 2;
        bottom = top + panelHeight;
        modeLeft = right - 10 - Math.min(146, (panelWidth - 26) / 2);
        listWidth = Math.min(224, (panelWidth - 30) / 2);
        listTop = top + 44;
        pageY = bottom - 55;
        rows = Math.max(1, (pageY - listTop - 3) / ROW_HEIGHT);
        buildButtons();
    }

    private void scan() {
        scanned = true;
        page = 0;
        invalidatePreview();
        selected = null;
        note = text("no_selection");
        try {
            files = PhotoFiles.list(folder);
            folderError = false;
        } catch (IOException | RuntimeException failure) {
            files = List.of();
            folderError = true;
            PhotoPackClient.LOGGER.warn("Could not list the PhotoPack directory", failure);
        }
    }

    private void buildButtons() {
        clearWidgets();
        setFocused(null);
        page = Math.min(page, pageCount() - 1);
        addRenderableWidget(CycleButton.builder((PhotoMode value) -> Component.translatable(value.translationKey()))
                .withValues(PhotoMode.values())
                .withInitialValue(mode)
                .withTooltip(value -> Tooltip.create(text("mode_hint")))
                .create(modeLeft, top + 4, right - 10 - modeLeft, 18, text("mode"), (button, value) -> {
                    mode = value;
                    PhotoPackClient.rememberMode(value);
                }));
        int start = page * rows;
        for (int index = start; index < Math.min(start + rows, files.size()); index++) {
            Path file = files.get(index);
            String name = file.getFileName().toString();
            String label = shortened(name, listWidth - 14);
            Button entry = Button.builder(Component.literal(label), button -> select(file))
                    .bounds(left + 10, listTop + (index - start) * ROW_HEIGHT, listWidth, 20)
                    .tooltip(Tooltip.create(Component.literal(name)))
                    .build();
            addRenderableWidget(entry);
        }
        Button previous = Button.builder(Component.literal("‹"), button -> changePage(-1))
                .bounds(left + 10, pageY, 19, 18).build();
        previous.active = page > 0;
        addRenderableWidget(previous);
        Button next = Button.builder(Component.literal("›"), button -> changePage(1))
                .bounds(left + 10 + listWidth - 19, pageY, 19, 18).build();
        next.active = page + 1 < pageCount();
        addRenderableWidget(next);

        int footerY = bottom - 29;
        int small = Math.min(89, (right - left - 34) / 4);
        Button open = Button.builder(text("open_folder"), button -> {
            if (!folderError) Util.getPlatform().openPath(folder);
        }).bounds(left + 10, footerY, small, 20).build();
        open.active = !folderError;
        addRenderableWidget(open);
        addRenderableWidget(Button.builder(text("refresh"), button -> {
            scan();
            buildButtons();
        }).bounds(left + 16 + small, footerY, small, 20).build());
        int showWidth = Math.min(140, right - left - 2 * small - 32);
        show = addRenderableWidget(Button.builder(text("show"), button -> showPreview())
                .bounds(right - 10 - showWidth, footerY, showWidth, 20).build());
        show.active = preview != null;
    }

    private int pageCount() {
        return Math.max(1, (files.size() + rows - 1) / rows);
    }

    private void changePage(int delta) {
        int newPage = Math.clamp(page + delta, 0, pageCount() - 1);
        if (newPage != page) {
            page = newPage;
            buildButtons();
        }
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (vertical != 0 && x >= left && x < left + listWidth + 20 && y >= listTop && y < pageY) {
            changePage(vertical > 0 ? -1 : 1);
            return true;
        }
        return super.mouseScrolled(x, y, horizontal, vertical);
    }

    private void select(Path file) {
        invalidatePreview();
        selected = file;
        note = text("loading");
        Minecraft client = minecraft;
        long ticket = request;
        try {
            DECODER.execute(() -> {
                if (request != ticket) return;
                try {
                    PhotoFiles.Decoded image = PhotoFiles.decode(folder, file);
                    if (request == ticket) client.execute(() -> loadPreview(ticket, image));
                } catch (PhotoFiles.InvalidPhoto invalid) {
                    String key = switch (invalid.reason()) {
                        case TOO_LARGE -> "too_large";
                        case INVALID -> "invalid";
                    };
                    client.execute(() -> setNote(ticket, key));
                } catch (IOException | RuntimeException failure) {
                    client.execute(() -> setNote(ticket, "invalid"));
                }
            });
        } catch (RejectedExecutionException busy) {
            setNote(ticket, "busy");
        }
    }

    private void loadPreview(long ticket, PhotoFiles.Decoded image) {
        if (ticket != request || minecraft.screen != this) return;
        try {
            preview = new PhotoTexture(image);
            sourceWidth = image.sourceWidth();
            sourceHeight = image.sourceHeight();
            show.active = true;
        } catch (RuntimeException failure) {
            PhotoPackClient.LOGGER.warn("Could not build a PhotoPack preview texture", failure);
            setNote(ticket, "invalid");
        }
    }

    private void setNote(long ticket, String translation) {
        if (ticket == request && minecraft.screen == this) note = text(translation);
    }

    private void showPreview() {
        if (preview == null || selected == null) return;
        PhotoTexture selectedTexture = preview;
        preview = null; // Transfer ownership before the screen's removed() hook runs.
        PhotoPackClient.show(selectedTexture, selected.getFileName().toString(), mode);
    }

    private void invalidatePreview() {
        request++;
        if (preview != null) preview.close();
        preview = null;
        if (show != null) show.active = false;
    }

    @Override
    public void removed() {
        invalidatePreview();
        super.removed();
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, width, height, 0xb0101115);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics, mouseX, mouseY, partialTick);
        graphics.fill(left, top, right, bottom, 0xff22262f);
        graphics.renderOutline(left, top, right - left, bottom - top, BORDER);
        graphics.fill(left + 1, top + 1, right - 1, top + 37, 0xff302e45);
        graphics.drawString(font, shortened(title.getString(), modeLeft - left - 15), left + 10, top + 9, 0xffffff);
        graphics.drawString(font, shortened(text("subtitle").getString(), right - left - 20),
                left + 10, top + 23, MUTED, false);
        graphics.drawCenteredString(font, Component.translatable("screen.photopack.page", page + 1, pageCount()),
                left + 10 + listWidth / 2, pageY + 5, MUTED);
        if (files.isEmpty()) {
            Component status = text(folderError ? "folder_error" : "empty");
            int y = listTop + 4;
            for (var line : font.split(status, listWidth)) {
                graphics.drawString(font, line, left + 10, y, MUTED, false);
                y += 12;
            }
        }
        drawPreview(graphics);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    private void drawPreview(GuiGraphics graphics) {
        int previewX = left + listWidth + 20;
        int previewWidth = right - 10 - previewX;
        int center = previewX + previewWidth / 2;
        int side = Math.min(previewWidth - 2, pageY - listTop - 40);
        if (side < 8) return;
        int x = center - side / 2;
        graphics.fill(x, listTop, x + side, listTop + side, 0xff17191d);
        if (preview != null) {
            double scale = Math.min((side - 2) / (double) preview.width(), (side - 2) / (double) preview.height());
            int drawnWidth = Math.max(1, (int) Math.round(preview.width() * scale));
            int drawnHeight = Math.max(1, (int) Math.round(preview.height() * scale));
            int drawnX = x + (side - drawnWidth) / 2;
            int drawnY = listTop + (side - drawnHeight) / 2;
            graphics.blit(preview.location(), drawnX, drawnY, drawnWidth, drawnHeight, 0.0f, 0.0f,
                    preview.width(), preview.height(), preview.width(), preview.height());
            int crop = Math.min(drawnWidth, drawnHeight);
            int cropX = drawnX + (drawnWidth - crop) / 2;
            int cropY = drawnY + (drawnHeight - crop) / 2;
            graphics.fill(drawnX, drawnY, drawnX + drawnWidth, cropY, 0x8c101014);
            graphics.fill(drawnX, cropY + crop, drawnX + drawnWidth, drawnY + drawnHeight, 0x8c101014);
            graphics.fill(drawnX, cropY, cropX, cropY + crop, 0x8c101014);
            graphics.fill(cropX + crop, cropY, drawnX + drawnWidth, cropY + crop, 0x8c101014);
            graphics.renderOutline(cropX, cropY, crop, crop, 0xffd9dde8);
            graphics.drawCenteredString(font, Component.translatable("screen.photopack.dimensions", sourceWidth, sourceHeight),
                    center, listTop + side + 15, MUTED);
            graphics.drawCenteredString(font, shortened(text("crop_hint").getString(), previewWidth),
                    center, listTop + side + 26, MUTED);
        } else {
            graphics.drawCenteredString(font, shortened(note.getString(), side - 6),
                    center, listTop + side / 2 - 4, MUTED);
        }
        if (selected != null) {
            graphics.drawCenteredString(font, shortened(selected.getFileName().toString(), previewWidth),
                    center, listTop + side + 4, 0xffffff);
        }
        graphics.renderOutline(x - 1, listTop - 1, side + 2, side + 2, BORDER);
    }

    private String shortened(String value, int available) {
        return font.width(value) <= available ? value : font.plainSubstrByWidth(value, available - font.width("…")) + "…";
    }

    private static Component text(String key) {
        return Component.translatable("screen.photopack." + key);
    }
}
