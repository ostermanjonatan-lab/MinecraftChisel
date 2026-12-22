package com.swaphammer.client;

import com.swaphammer.Config;
import com.swaphammer.Families;
import com.swaphammer.HammerItem;
import com.swaphammer.HammerSettings;
import com.swaphammer.HammerSettings.Entry;
import com.swaphammer.SwapLogic;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.fml.ModList;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

public class HammerScreen extends Screen {
    private static final int W = 302, H = 202, TEXT = 0x404040, RED = 0x9C0000, WHITE = 0xFFFFFFFF;
    private static final int LEFT = 8, RIGHT = 196, COL = 178, SIDE = 98;
    private static final int SLOTS_Y = 68, GRID_Y = 118, HOTBAR_Y = 176, LIST_Y = 130, ROW = 16, ROWS = 4;
    private static final int TARGET = -1;
    private static final ResourceLocation BUTTON = ResourceLocation.withDefaultNamespace("widget/button");
    private static final ResourceLocation BUTTON_LIT = ResourceLocation.withDefaultNamespace("widget/button_highlighted");

    private final boolean chipped = ModList.get().isLoaded(Families.CHIPPED);
    private HammerItem hammer;
    private HammerSettings settings;
    private int x0, y0, selected, gridScroll, listScroll, confirm = -1;
    private boolean variantsTab;
    private String search = "", name;
    private EditBox searchBox;
    private Button save;
    private BlockHitResult hit;
    private List<Item> variants = List.of();

    private BlockState[] cells = new BlockState[81];
    private final boolean[] marked = new boolean[81];
    private int count;

    public HammerScreen() {
        super(Component.translatable("swaphammer.title"));
    }

    @Override
    protected void init() {
        ItemStack stack = SwapHammerClient.held();
        if (!(stack.getItem() instanceof HammerItem item)) {
            onClose();
            return;
        }
        if (hammer == null) {
            hammer = item;
            settings = item.settings(stack);
            name = settings.palette();
            if (minecraft.hitResult instanceof BlockHitResult b && b.getType() == HitResult.Type.BLOCK) hit = b;
        }
        x0 = (width - W) / 2;
        y0 = (height - H) / 2;
        build();
        refresh();
    }

    private void change(HammerSettings next) {
        settings = next;
        SwapHammerClient.update(next);
        refresh();
    }

    private void build() {
        clearWidgets();
        searchBox = null;

        int free = COL - 6, sum = 0;
        int[] widths = new int[4];
        for (int i = 0; i < 4; i++) sum += widths[i] = font.width(shapeName(i));
        int x = x0 + LEFT;
        for (int i = 0; i < 4; i++) {
            int shape = i, w = i == 3 ? x0 + LEFT + COL - x : widths[i] + (free - sum) / 4;
            addRenderableWidget(new Toggle(x, y0 + 20, w, 16, shapeName(i), () -> settings.shape() == shape, b -> {
                change(settings.withShape(shape).withRadius(Math.max(1, settings.radius())));
                build();
            }));
            x += w + 2;
        }

        SizeSlider slider = addRenderableWidget(new SizeSlider(x0 + LEFT, y0 + 38, 64, 16));
        slider.active = settings.shape() != HammerSettings.SINGLE;
        String fuzzy = HammerSettings.FUZZY[settings.fuzzy()];
        Button fuzzyButton = Button.builder(Component.translatable("swaphammer.fuzzy", Component.translatable("swaphammer.fuzzy." + fuzzy)), b -> {
            int next = (settings.fuzzy() + 1) % HammerSettings.FUZZY.length;
            if (next == HammerSettings.FUZZY_CHIPPED && !chipped) next++;
            change(settings.withFuzzy(next));
            build();
        }).bounds(x0 + LEFT + 66, y0 + 38, COL - 66, 16).build();
        fuzzyButton.setTooltip(Tooltip.create(Component.translatable("swaphammer.fuzzy." + fuzzy + ".tip")));
        addRenderableWidget(fuzzyButton);

        addRenderableWidget(new Toggle(x0 + LEFT, y0 + 100, 58, 16, Component.translatable("swaphammer.inventory"), () -> !variantsTab, b -> tab(false)));
        if (chipped) {
            addRenderableWidget(new Toggle(x0 + LEFT + 60, y0 + 100, 48, 16, Component.translatable("swaphammer.chipped"), () -> variantsTab, b -> tab(true)));
        }
        if (variantsTab) {
            searchBox = new EditBox(font, x0 + LEFT + 111, y0 + 101, COL - 112, 14, Component.translatable("swaphammer.search"));
            searchBox.setHint(Component.translatable("swaphammer.search"));
            searchBox.setValue(search);
            searchBox.setResponder(v -> {
                search = v;
                gridScroll = 0;
                refresh();
            });
            addRenderableWidget(searchBox);
        }

        EditBox nameBox = new EditBox(font, x0 + RIGHT + 1, y0 + 113, 60, 14, Component.translatable("swaphammer.name"));
        nameBox.setHint(Component.translatable("swaphammer.name"));
        nameBox.setMaxLength(16);
        nameBox.setValue(name);
        nameBox.setResponder(v -> {
            name = v;
            if (save != null) save.active = canSave();
        });
        addRenderableWidget(nameBox);
        save = addRenderableWidget(Button.builder(Component.translatable("swaphammer.save"), b -> {
            Palettes.save(name.trim(), settings.mix());
            change(settings.withMix(settings.mix(), name.trim()));
            confirm = -1;
        }).bounds(x0 + RIGHT + 64, y0 + 112, 34, 16).build());
        save.active = canSave();
    }

    private boolean canSave() {
        return !name.isBlank() && !settings.mix().isEmpty();
    }

    private void tab(boolean chippedTab) {
        variantsTab = chippedTab;
        gridScroll = 0;
        build();
        refresh();
    }

    private Component shapeName(int shape) {
        return Component.translatable("swaphammer.shape." + HammerSettings.SHAPES[shape]);
    }

    /** The block the Chipped tab is about. */
    private Item current() {
        if (selected == TARGET) return settings.target().map(id -> net.minecraft.core.registries.BuiltInRegistries.ITEM.get(id)).orElse(null);
        return selected < settings.mix().size() ? settings.mix().get(selected).asItem() : null;
    }

    private void refresh() {
        if (save != null) save.active = canSave();
        Item item = current();
        String q = search.trim().toLowerCase(Locale.ROOT);
        variants = item == null || !variantsTab ? List.of() : Families.variants(item).stream()
                .filter(SwapLogic::placeable)
                .filter(v -> v.getDescription().getString().toLowerCase(Locale.ROOT).contains(q)).toList();
        gridScroll = Math.clamp(gridScroll, 0, maxGridScroll());

        count = 0;
        cells = new BlockState[81];
        if (hit == null) return;
        Direction[] axes = SwapLogic.axes(hit.getDirection(), minecraft.player);
        Set<BlockPos> set = SwapLogic.positions(minecraft.level, hit.getBlockPos(), hit.getDirection(), minecraft.player, settings, hammer);
        count = set.size();
        for (int i = 0; i < 81; i++) {
            BlockPos p = SwapLogic.at(hit.getBlockPos(), axes, i % 9 - 4, 4 - i / 9);
            cells[i] = minecraft.level.getBlockState(p);
            marked[i] = set.contains(p);
        }
    }

    @Override
    public void tick() {
        if (SwapHammerClient.held().getItem() != hammer) onClose();
    }

    private int gridCells() {
        return variants.isEmpty() ? 0 : variants.size() + (hasRandom() ? 1 : 0);
    }

    /** Random is a choice for the mix, not for the block being replaced. */
    private boolean hasRandom() {
        return selected != TARGET && search.isBlank() && variants.size() > 1;
    }

    private int maxGridScroll() {
        return Math.max(0, (gridCells() + 8) / 9 - 3);
    }

    // ---- Drawing ----

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        renderTransparentBackground(g);
        panel(g, x0, y0, W, H);
        label(g, title, LEFT, 8, TEXT);
        label(g, Component.translatable("swaphammer.replace"), LEFT, 58, TEXT);
        label(g, Component.translatable("swaphammer.with"), LEFT + 48, 58, TEXT);
        label(g, Component.translatable("swaphammer.preview"), RIGHT, 8, TEXT);
        label(g, Component.translatable("swaphammer.palettes"), RIGHT, 102, TEXT);

        slot(g, LEFT, SLOTS_Y);
        settings.target().ifPresent(id -> item(g, new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(id)), LEFT, SLOTS_Y, null));
        if (settings.target().isEmpty()) label(g, Component.translatable("swaphammer.any"), LEFT, 89, TEXT);
        arrow(g, x0 + LEFT + 25, y0 + SLOTS_Y + 3);
        int total = settings.totalWeight();
        for (int i = 0; i < HammerSettings.MAX_MIX; i++) {
            int x = LEFT + 48 + i * 18;
            slot(g, x, SLOTS_Y);
            if (i < settings.mix().size()) {
                Entry e = settings.mix().get(i);
                item(g, new ItemStack(e.asItem()), x, SLOTS_Y, e.random() ? "?" : null);
                String share = String.valueOf(Math.round(100F * e.weight() / total));
                g.drawString(font, share, x0 + x + 9 - font.width(share) / 2, y0 + 89, TEXT, false);
            }
        }
        frame(g, selected == TARGET ? LEFT : LEFT + 48 + selected * 18, SLOTS_Y);

        for (int i = 0; i < 27; i++) slot(g, LEFT + i % 9 * 18, GRID_Y + i / 9 * 18);
        for (int i = 0; i < 9; i++) slot(g, LEFT + i * 18, HOTBAR_Y);
        for (int i = 0; i < 27; i++) {
            int x = LEFT + i % 9 * 18, y = GRID_Y + i / 9 * 18;
            if (!variantsTab) {
                stack(g, minecraft.player.getInventory().getItem(i + 9), x, y);
                continue;
            }
            int at = i + gridScroll * 9;
            if (at >= gridCells()) continue;
            if (hasRandom() && at == 0) {
                item(g, new ItemStack(variants.getFirst()), x, y, "?");
            } else {
                item(g, new ItemStack(variants.get(at - (hasRandom() ? 1 : 0))), x, y, null);
            }
        }
        for (int i = 0; i < 9; i++) stack(g, minecraft.player.getInventory().getItem(i), LEFT + i * 18, HOTBAR_Y);
        if (variantsTab && maxGridScroll() > 0) scrollbar(g, LEFT + 165, GRID_Y, 54, gridScroll, maxGridScroll());

        preview(g);
        palettes(g, mouseX, mouseY);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        int grid = cellAt(mouseX, mouseY, LEFT, GRID_Y, 9, 3), bar = cellAt(mouseX, mouseY, LEFT, HOTBAR_Y, 9, 1);
        int mix = cellAt(mouseX, mouseY, LEFT + 48, SLOTS_Y, 5, 1);
        if (cellAt(mouseX, mouseY, LEFT, SLOTS_Y, 1, 1) == 0) {
            List<Component> lines = new ArrayList<>();
            lines.add(settings.target().isEmpty() ? Component.translatable("swaphammer.any.tip") : current(settings.target()).getDescription());
            lines.add(gray("swaphammer.target.tip"));
            tip(g, lines, mouseX, mouseY);
        } else if (mix >= 0) {
            List<Component> lines = new ArrayList<>();
            if (mix < settings.mix().size()) {
                Entry e = settings.mix().get(mix);
                lines.add(e.random() ? Component.translatable("swaphammer.random_of", e.asItem().getDescription()) : e.asItem().getDescription());
                lines.add(gray("swaphammer.share.tip"));
                lines.add(gray("swaphammer.clear.tip"));
            } else {
                lines.add(Component.translatable("swaphammer.empty.tip"));
            }
            tip(g, lines, mouseX, mouseY);
        } else if (grid >= 0 && variantsTab) {
            int at = grid + gridScroll * 9;
            if (at < gridCells()) {
                boolean random = hasRandom() && at == 0;
                tip(g, List.of(random ? Component.translatable("swaphammer.random_of", variants.getFirst().getDescription())
                        : variants.get(at - (hasRandom() ? 1 : 0)).getDescription()), mouseX, mouseY);
            }
        } else if (grid >= 0 || bar >= 0) {
            ItemStack s = minecraft.player.getInventory().getItem(grid >= 0 ? grid + 9 : bar);
            if (!s.isEmpty()) tip(g, List.of(s.getHoverName()), mouseX, mouseY);
        }
    }

    private static Item current(Optional<ResourceLocation> id) {
        return id.map(net.minecraft.core.registries.BuiltInRegistries.ITEM::get).orElse(Items.AIR);
    }

    private Component gray(String key) {
        return Component.translatable(key).withStyle(net.minecraft.ChatFormatting.GRAY);
    }

    private void tip(GuiGraphics g, List<Component> lines, int x, int y) {
        g.renderComponentTooltip(font, lines, x, y);
    }

    private void label(GuiGraphics g, Component text, int x, int y, int color) {
        g.drawString(font, text, x0 + x, y0 + y, color, false);
    }

    private static void panel(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x + 1, y, x + w - 1, y + h, 0xFF000000);
        g.fill(x, y + 1, x + w, y + h - 1, 0xFF000000);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF555555);
        g.fill(x + 1, y + 1, x + w - 3, y + h - 3, WHITE);
        g.fill(x + 3, y + 3, x + w - 3, y + h - 3, 0xFFC6C6C6);
    }

    private void inset(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x0 + x, y0 + y, x0 + x + w, y0 + y + h, WHITE);
        g.fill(x0 + x, y0 + y, x0 + x + w - 1, y0 + y + h - 1, 0xFF373737);
        g.fill(x0 + x + 1, y0 + y + 1, x0 + x + w - 1, y0 + y + h - 1, 0xFF8B8B8B);
    }

    private void slot(GuiGraphics g, int x, int y) {
        inset(g, x, y, 18, 18);
    }

    private void frame(GuiGraphics g, int x, int y) {
        g.renderOutline(x0 + x - 1, y0 + y - 1, 20, 20, 0xFF000000);
        g.renderOutline(x0 + x, y0 + y, 18, 18, WHITE);
    }

    private void item(GuiGraphics g, ItemStack stack, int x, int y, String note) {
        g.renderItem(stack, x0 + x + 1, y0 + y + 1);
        if (note != null) g.renderItemDecorations(font, stack, x0 + x + 1, y0 + y + 1, note);
    }

    private void stack(GuiGraphics g, ItemStack stack, int x, int y) {
        if (stack.isEmpty()) return;
        g.renderItem(stack, x0 + x + 1, y0 + y + 1);
        g.renderItemDecorations(font, stack, x0 + x + 1, y0 + y + 1);
    }

    private static void arrow(GuiGraphics g, int x, int y) {
        g.fill(x, y + 4, x + 9, y + 7, 0xFF8B8B8B);
        for (int i = 0; i < 6; i++) g.fill(x + 9 + i, y + i, x + 10 + i, y + 11 - i, 0xFF8B8B8B);
    }

    private void scrollbar(GuiGraphics g, int x, int y, int h, int at, int max) {
        inset(g, x, y, 12, h);
        int top = y0 + y + 1 + (h - 17) * at / max;
        g.blitSprite(BUTTON, x0 + x + 1, top, 10, 15);
    }

    @SuppressWarnings("deprecation")
    private void preview(GuiGraphics g) {
        inset(g, RIGHT, 20, 56, 56);
        for (int i = 0; i < 81; i++) {
            BlockState state = cells[i];
            if (state == null || state.isAir()) continue;
            int x = x0 + RIGHT + 1 + i % 9 * 6, y = y0 + 21 + i / 9 * 6;
            TextureAtlasSprite sprite = minecraft.getBlockRenderer().getBlockModelShaper().getParticleIcon(state);
            g.blit(x, y, 0, 6, 6, sprite);
        }
        for (int i = 0; i < 81; i++) {
            if (!marked[i] || hit == null) continue;
            int x = x0 + RIGHT + 1 + i % 9 * 6, y = y0 + 21 + i / 9 * 6;
            if (i < 9 || !marked[i - 9]) g.fill(x, y, x + 6, y + 1, WHITE);
            if (i > 71 || !marked[i + 9]) g.fill(x, y + 5, x + 6, y + 6, WHITE);
            if (i % 9 == 0 || !marked[i - 1]) g.fill(x, y, x + 1, y + 6, WHITE);
            if (i % 9 == 8 || !marked[i + 1]) g.fill(x + 5, y, x + 6, y + 6, WHITE);
        }
        if (hit == null) {
            g.drawWordWrap(font, Component.translatable("swaphammer.no_view"), x0 + RIGHT, y0 + 79, SIDE, TEXT);
            return;
        }
        label(g, Component.translatable(count == 1 ? "swaphammer.block" : "swaphammer.blocks", count), RIGHT, 79, TEXT);
        label(g, Component.translatable("swaphammer.durability", count * Config.DURABILITY_PER_BLOCK.get()), RIGHT, 89, TEXT);

        int row = 0;
        for (Entry e : settings.mix()) {
            int need = Math.round((float) count * e.weight() / settings.totalWeight());
            int lack = need - SwapLogic.available(minecraft.player, e);
            if (lack <= 0 || row > 1) continue;
            if (row == 0) label(g, Component.translatable("swaphammer.missing"), RIGHT + 60, 21, RED);
            int y = 32 + row++ * 18;
            g.renderItem(new ItemStack(e.asItem()), x0 + RIGHT + 60, y0 + y);
            label(g, Component.literal(String.valueOf(lack)), RIGHT + 79, y + 5, RED);
        }
    }

    private boolean over(double mx, double my, int x, int y, int w, int h) {
        return mx >= x0 + x && mx < x0 + x + w && my >= y0 + y && my < y0 + y + h;
    }

    private void button(GuiGraphics g, int x, int y, int w, Component text, int mx, int my, boolean on) {
        g.blitSprite(on || over(mx, my, x, y, w, ROW) ? BUTTON_LIT : BUTTON, x0 + x, y0 + y, w, ROW);
        g.drawCenteredString(font, text, x0 + x + w / 2, y0 + y + 4, WHITE);
    }

    private void palettes(GuiGraphics g, int mx, int my) {
        List<Palettes.Palette> all = Palettes.all();
        listScroll = Math.clamp(listScroll, 0, Math.max(0, all.size() - ROWS));
        for (int i = 0; i < ROWS && i + listScroll < all.size(); i++) {
            int at = i + listScroll, y = LIST_Y + i * ROW;
            Palettes.Palette p = all.get(at);
            if (at == confirm) {
                label(g, Component.translatable("swaphammer.delete"), RIGHT, y + 4, RED);
                button(g, RIGHT + 44, y, 28, CommonComponents.GUI_YES, mx, my, false);
                button(g, RIGHT + 73, y, 25, CommonComponents.GUI_NO, mx, my, false);
                continue;
            }
            boolean on = p.name().equals(settings.palette());
            g.blitSprite(on || over(mx, my, RIGHT, y, 80, ROW) ? BUTTON_LIT : BUTTON, x0 + RIGHT, y0 + y, 80, ROW);
            if (!p.mix().isEmpty()) {
                g.pose().pushPose();
                g.pose().translate(x0 + RIGHT + 3, y0 + y + 2, 0);
                g.pose().scale(0.75F, 0.75F, 1);
                g.renderItem(new ItemStack(p.mix().getFirst().asItem()), 0, 0);
                g.pose().popPose();
            }
            g.drawString(font, font.plainSubstrByWidth(p.name(), 60), x0 + RIGHT + 18, y0 + y + 4, WHITE);
            button(g, RIGHT + 82, y, 16, Component.literal("x"), mx, my, false);
        }
    }

    // ---- Input ----

    private int cellAt(double mx, double my, int x, int y, int columns, int rows) {
        if (!over(mx, my, x, y, columns * 18, rows * 18)) return -1;
        return (int) (mx - x0 - x) / 18 + (int) (my - y0 - y) / 18 * columns;
    }

    private void put(Item item, boolean random) {
        if (!SwapLogic.placeable(item)) return;
        if (selected == TARGET) {
            change(settings.withTarget(Optional.of(Families.id(item))));
            return;
        }
        List<Entry> mix = new ArrayList<>(settings.mix());
        for (int i = 0; i < mix.size(); i++) {
            if (i != selected && mix.get(i).asItem() == item && mix.get(i).random() == random) {
                selected = i;
                refresh();
                return;
            }
        }
        if (selected < mix.size()) mix.set(selected, new Entry(Families.id(item), mix.get(selected).weight(), random));
        else mix.add(new Entry(Families.id(item), 2, random));
        change(settings.withMix(mix, ""));
    }

    private void share(int i, int step) {
        List<Entry> mix = new ArrayList<>(settings.mix());
        Entry e = mix.get(i);
        mix.set(i, new Entry(e.item(), Math.clamp(e.weight() + step, 1, HammerSettings.MAX_WEIGHT), e.random()));
        change(settings.withMix(mix, ""));
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (cellAt(mx, my, LEFT, SLOTS_Y, 1, 1) == 0) {
            selected = TARGET;
            if (button == 1) change(settings.withTarget(Optional.empty()));
            else refresh();
            return true;
        }
        int i = cellAt(mx, my, LEFT + 48, SLOTS_Y, 5, 1);
        if (i >= 0) {
            boolean filled = i < settings.mix().size();
            if (button == 1 && filled) {
                List<Entry> mix = new ArrayList<>(settings.mix());
                mix.remove(i);
                selected = Math.min(i, mix.size());
                change(settings.withMix(mix, ""));
            } else if (filled && selected == i) {
                share(i, 1);
            } else {
                selected = Math.min(i, settings.mix().size());
                refresh();
            }
            return true;
        }
        i = cellAt(mx, my, LEFT, GRID_Y, 9, 3);
        if (i >= 0) {
            if (!variantsTab) {
                put(minecraft.player.getInventory().getItem(i + 9).getItem(), false);
            } else if (i + gridScroll * 9 < gridCells()) {
                int at = i + gridScroll * 9;
                boolean random = hasRandom() && at == 0;
                put(random ? variants.getFirst() : variants.get(at - (hasRandom() ? 1 : 0)), random);
            }
            return true;
        }
        i = cellAt(mx, my, LEFT, HOTBAR_Y, 9, 1);
        if (i >= 0) {
            put(minecraft.player.getInventory().getItem(i).getItem(), false);
            return true;
        }
        if (over(mx, my, RIGHT, LIST_Y, SIDE, ROW * ROWS)) {
            int at = (int) (my - y0 - LIST_Y) / ROW + listScroll;
            if (at < Palettes.all().size()) palette(at, mx - x0 - RIGHT);
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    private void palette(int at, double x) {
        if (at == confirm) {
            if (x >= 44 && x < 72) Palettes.delete(at);
            if (x >= 44) confirm = -1;
        } else if (x >= 82) {
            confirm = at;
        } else if (x < 80) {
            Palettes.Palette p = Palettes.all().get(at);
            confirm = -1;
            selected = 0;
            name = p.name();
            change(settings.withMix(p.mix(), p.name()));
            build();
        }
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        int step = dy > 0 ? 1 : -1;
        int i = cellAt(mx, my, LEFT + 48, SLOTS_Y, 5, 1);
        if (i >= 0 && i < settings.mix().size()) {
            share(i, step);
            return true;
        }
        if (variantsTab && over(mx, my, LEFT, GRID_Y, COL, 54)) {
            gridScroll = Math.clamp(gridScroll - step, 0, maxGridScroll());
            return true;
        }
        if (over(mx, my, RIGHT, LIST_Y, SIDE, ROW * ROWS)) {
            listScroll -= step;
            return true;
        }
        return super.mouseScrolled(mx, my, dx, dy);
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (getFocused() instanceof EditBox box && box.canConsumeInput() && key != 256) return super.keyPressed(key, scan, modifiers) || true;
        if (SwapHammerClient.MENU.matches(key, scan) || minecraft.options.keyInventory.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ---- Widgets ----

    /** A vanilla button with a white frame while it is chosen. */
    private static class Toggle extends Button {
        private final java.util.function.BooleanSupplier on;

        Toggle(int x, int y, int w, int h, Component text, java.util.function.BooleanSupplier on, OnPress press) {
            super(x, y, w, h, text, press, DEFAULT_NARRATION);
            this.on = on;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partial) {
            super.renderWidget(g, mouseX, mouseY, partial);
            if (on.getAsBoolean()) {
                g.fill(getX() + 1, getY() + 1, getX() + width - 1, getY() + height - 1, 0x503C64B4);
                g.renderOutline(getX(), getY(), width, height, WHITE);
            }
        }
    }

    private class SizeSlider extends AbstractSliderButton {
        SizeSlider(int x, int y, int w, int h) {
            super(x, y, w, h, CommonComponents.EMPTY, 0);
            value = (Math.max(1, settings.radius()) - 1) / (double) (hammer.maxRadius() - 1);
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            int n = settings.size();
            setMessage(settings.shape() == HammerSettings.LINE ? Component.translatable("swaphammer.length", n)
                    : Component.translatable(settings.shape() == HammerSettings.CONNECTED ? "swaphammer.range" : "swaphammer.size", n + "×" + n));
        }

        @Override
        protected void applyValue() {
            int steps = hammer.maxRadius() - 1;
            int radius = 1 + (int) Math.round(value * steps);
            value = (radius - 1) / (double) steps;
            if (radius != settings.radius()) change(settings.withRadius(radius));
        }
    }
}
