package morltal.being.client.hub;

import morltal.being.breast.BreastShape;
import morltal.being.client.MortalFormClient;
import morltal.being.client.custom.Customization;
import morltal.being.client.custom.CustomizationStore;
import morltal.being.custom.Gender;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.text.Text;

import java.util.List;
import java.util.Locale;

/**
 * The customization panel, opened with J (rebindable under "Mortal Form" in Controls).
 *
 * <p>Every control writes to {@link CustomizationStore} as you move it, and the renderer reads
 * that store every frame, so there is no OK/Apply step: your model matches the panel the moment
 * you close it. The file is written once on close rather than on every slider tick - the value
 * in memory is what renders, the file is only what survives the game.
 *
 * <p>The chest sliders are not cosmetic labels over a fixed mesh - each one moves a value that
 * {@code BreastGeometry} turns into box dimensions, so the model actually changes shape. The
 * ranges come from {@link BreastShape}, which is also what clamps a hand-edited config, so the
 * slider can never set a value the loader would refuse.
 */
public final class CustomizationScreen extends Screen {

    private static final int PANEL_COLOR = 0xB0101010;
    private static final int PANEL_BORDER = 0xFF3A3A3A;
    private static final int PANEL_INNER = 0xFF1A1A1A;
    private static final int TEXT = 0xFFFFFFFF;
    private static final int TEXT_MUTED = 0xFFB8B8B8;
    private static final int TEXT_DIM = 0xFF7A7A7A;

    private final CustomizationStore store;
    private ButtonWidget genderButton;
    private ButtonWidget breastButton;
    private ButtonWidget uvButton;
    private ButtonWidget physicsButton;

    /**
     * False while {@link #init()} is still building the widgets.
     *
     * <p>{@code SliderWidget}'s constructor can call {@link ShapeSlider#applyValue()}, and at
     * that moment this screen's slider fields hold their zero defaults rather than the ranges
     * they will have. Writing through then would save a shape nobody chose, which is how a
     * panel corrupts a config just by being opened.
     */
    private boolean armed;

    public CustomizationScreen(CustomizationStore store) {
        super(Text.translatable("screen.mortal-form.customize"));
        this.store = store;
    }

    @Override
    protected void init() {
        armed = false;
        int centerX = this.width / 2;
        int left = centerX - 110;
        int y = Math.max(30, this.height / 2 - 110);

        genderButton = ButtonWidget.builder(genderLabel(), button -> {
            store.toggleGender();
            refresh();
        }).dimensions(left, y, 220, 18).build();
        addDrawableChild(genderButton);

        breastButton = ButtonWidget.builder(breastLabel(), button -> {
            store.toggleBreast();
            refresh();
        }).dimensions(left, y + 18, 220, 18).build();
        addDrawableChild(breastButton);

        uvButton = ButtonWidget.builder(uvLabel(), button -> {
            store.cycleUvPreset();
            refresh();
        }).dimensions(left, y + 36, 220, 18).build();
        addDrawableChild(uvButton);

        physicsButton = ButtonWidget.builder(physicsLabel(), button -> {
            store.togglePhysics();
            refresh();
        }).dimensions(left, y + 54, 220, 18).build();
        addDrawableChild(physicsButton);

        BreastShape shape = store.get().shape();
        addDrawableChild(slider(left, y + 78, "size", BreastShape.MIN_SIZE, BreastShape.MAX_SIZE,
                shape.size(), (base, value) -> base.withSize(value)));
        addDrawableChild(slider(left, y + 96, "separation", BreastShape.MIN_SEPARATION,
                BreastShape.MAX_SEPARATION, shape.separation(),
                (base, value) -> base.withSeparation(value)));
        addDrawableChild(slider(left, y + 114, "height", BreastShape.MIN_HEIGHT,
                BreastShape.MAX_HEIGHT, shape.height(), (base, value) -> base.withHeight(value)));
        addDrawableChild(slider(left, y + 132, "depth", BreastShape.MIN_DEPTH,
                BreastShape.MAX_DEPTH, shape.depth(), (base, value) -> base.withDepth(value)));
        addDrawableChild(slider(left, y + 150, "cleavage", BreastShape.MIN_CLEAVAGE,
                BreastShape.MAX_CLEAVAGE, shape.cleavage(), (base, value) -> base.withCleavage(value)));

        addDrawableChild(ButtonWidget.builder(Text.translatable("gui.done"), button -> close())
                .dimensions(left, y + 174, 220, 18).build());

        armed = true;
        refresh();
    }

    private SliderWidget slider(int x, int y, String key, double min, double max, double initial,
                                java.util.function.BiFunction<BreastShape, Double, BreastShape> update) {
        return new ShapeSlider(x, y, 220, 16, key, min, max, initial, update);
    }

    private void refresh() {
        Customization current = store.get();
        if (genderButton != null) {
            genderButton.setMessage(genderLabel());
        }
        if (breastButton != null) {
            breastButton.setMessage(breastLabel());
            breastButton.active = current.gender() == Gender.FEMALE;
        }
        if (uvButton != null) {
            uvButton.setMessage(uvLabel());
            uvButton.active = current.gender() == Gender.FEMALE && current.breastEnabled();
        }
        if (physicsButton != null) {
            physicsButton.setMessage(physicsLabel());
            physicsButton.active = current.gender() == Gender.FEMALE && current.breastEnabled();
        }
    }

    private Text genderLabel() {
        Gender gender = store.get().gender();
        return Text.translatable("screen.mortal-form.gender", Text.translatable(
                "gender.mortal-form." + gender.name().toLowerCase(Locale.ROOT)));
    }

    private Text breastLabel() {
        if (store.get().gender() != Gender.FEMALE) {
            return Text.translatable("screen.mortal-form.breast_female_only");
        }
        boolean on = store.get().breastEnabled();
        return Text.translatable("screen.mortal-form.breast",
                Text.translatable(on ? "options.on" : "options.off"));
    }

    private Text uvLabel() {
        return Text.translatable("screen.mortal-form.uv", store.get().uvPreset().label());
    }

    private Text physicsLabel() {
        boolean on = store.get().physics();
        return Text.translatable("screen.mortal-form.physics",
                Text.translatable(on ? "options.on" : "options.off"));
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        // Simple neutral overlay: black/grey, no colored blur tint.
        context.fill(0, 0, this.width, this.height, 0x88000000);
        drawPanel(context);
    }

    private void drawPanel(DrawContext context) {
        int centerX = this.width / 2;
        int panelTop = Math.max(30, this.height / 2 - 110) - 34;
        int panelBottom = panelTop + 246;
        int left = centerX - 124;
        int right = centerX + 124;

        context.fill(left, panelTop, right, panelBottom, PANEL_COLOR);
        context.fill(left, panelTop, right, panelTop + 1, PANEL_BORDER);
        context.fill(left, panelBottom - 1, right, panelBottom, PANEL_BORDER);
        context.fill(left, panelTop, left + 1, panelBottom, PANEL_BORDER);
        context.fill(right - 1, panelTop, right, panelBottom, PANEL_BORDER);
        context.fill(left + 1, panelTop + 1, right - 1, panelTop + 22, PANEL_INNER);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);

        Customization current = store.get();
        int centerX = this.width / 2;
        int y = Math.max(30, this.height / 2 - 110);

        context.drawCenteredTextWithShadow(this.textRenderer, this.title, centerX, y - 24, TEXT);

        Text arms = Text.translatable(current.gender() == Gender.FEMALE
                ? "screen.mortal-form.arms_female"
                : "screen.mortal-form.arms_male");
        context.drawCenteredTextWithShadow(this.textRenderer, arms, centerX, y - 12, TEXT_MUTED);

        MortalFormClient holder = MortalFormClient.get();
        if (holder != null) {
            List<String> garments = holder.clothesNames(current.gender());
            Text clothes = garments.isEmpty()
                    ? Text.translatable("screen.mortal-form.clothes_none")
                    : Text.translatable("screen.mortal-form.clothes", String.join(", ", garments));
            context.drawCenteredTextWithShadow(this.textRenderer, clothes, centerX, y + 196,
                    TEXT_DIM);
        }
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void close() {
        // Closing is the natural moment to persist: the sliders may have changed the shape
        // hundreds of times while this screen was open, and only the final value matters.
        // Escape does not route through here, which is why the client tick flushes whenever no
        // screen is open - that covers every way out of this screen, including a crash-free exit.
        store.flush();
        super.close();
    }

    /** One labelled float slider, wired straight into the store. */
    private final class ShapeSlider extends SliderWidget {

        private final String key;
        private final double min;
        private final double max;
        private final java.util.function.BiFunction<BreastShape, Double, BreastShape> update;

        ShapeSlider(int x, int y, int width, int height, String key, double min, double max,
                    double initial, java.util.function.BiFunction<BreastShape, Double, BreastShape> update) {
            super(x, y, width, height, Text.empty(), normalize(initial, min, max));
            this.key = key;
            this.min = min;
            this.max = max;
            this.update = update;
            updateMessage();
        }

        private static double normalize(double value, double min, double max) {
            if (max <= min) {
                return 0.0;
            }
            return Math.max(0.0, Math.min(1.0, (value - min) / (max - min)));
        }

        private double actual() {
            return min + (max - min) * this.value;
        }

        @Override
        protected void updateMessage() {
            setMessage(Text.translatable("screen.mortal-form.shape." + key,
                    String.format(Locale.ROOT, "%.2f", actual())));
        }

        @Override
        protected void applyValue() {
            if (!armed) {
                return;
            }
            BreastShape base = store.get().shape();
            store.setShape(update.apply(base, actual()));
        }
    }
}
