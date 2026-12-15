package com.plortinus.comprehensibleinput.client;

import com.plortinus.comprehensibleinput.LearningLevel;
import com.plortinus.comprehensibleinput.LearningSettings;
import com.plortinus.comprehensibleinput.NarrationPace;
import com.plortinus.comprehensibleinput.NarrationPace.Mode;
import java.util.Locale;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class PacingScreen extends LearningMenu {
	private boolean failed;

	PacingScreen(ComprehensibleInputClient mod, Screen parent) {
		super(mod, parent, "paceTitle");
	}

	private static String key(Mode mode) { return "pace." + mode.name().toLowerCase(Locale.ROOT); }

	static Component summary(LearningSettings learning) {
		if (learning.level() == LearningLevel.ORIGINAL) return label("originalHint");
		var pace = learning.pace();
		if (pace.mode() == Mode.ON_DEMAND) return label("manualHint");
		if (pace.followsActions(learning.level())) return label("followSummary");
		if (pace.mode() == Mode.PRACTICE) return label("practiceSummary");
		return label("fixedSummary", pace.gapFor(learning.level()));
	}

	private void save(NarrationPace next) {
		failed = !mod.selectPace(next);
		rebuildWidgets();
	}

	@Override
	protected void buildMenu() {
		var pace = mod.learning.pace();
		var level = mod.learning.level();
		text(title, 0);
		for (var mode : Mode.values()) {
			button(choice(label(key(mode)), pace.mode() == mode), mode.ordinal() * 97, 23, 94,
					() -> save(pace.withMode(mode)));
		}
		boolean adaptive = pace.adaptsToActions(level);
		String hint = adaptive ? "paceAdaptive" : pace.followsActions(level) ? "paceFollow" : key(pace.mode());
		text(label(hint + ".hint"), 50);
		text(label(hint + ".detail"), 64);

		if (pace.mode() == Mode.IMMERSIVE) {
			var gaps = level == LearningLevel.BEGINNER ? NarrationPace.BEGINNER_GAPS : NarrationPace.GAPS;
			var gap = CycleButton.<Integer>builder(s -> label("paceGap", s == 0 ? label("paceFollow") : label("seconds", s)),
					NarrationPace.DEFAULT.gapFor(level)).withValues(gaps).displayOnlyValue()
					.create(left, top + 89, WIDTH, 20, label("nextPrompt"), (b, s) -> save(pace.withGap(level, s)));
			gap.setValue(pace.gapFor(level));
			gap.setTooltip(Tooltip.create(label("cycleHint")));
			addRenderableWidget(gap);
		}
		var duration = CycleButton.<Integer>builder(s -> label("paceDuration", s == 0
				? label("paceAuto", level.readingTicks / 20) : label("seconds", s)), 0)
				.withValues(NarrationPace.DURATIONS).displayOnlyValue()
				.create(left, top + 115, WIDTH, 20, label("readTime"), (b, s) -> save(pace.withReading(s)));
		duration.setValue(pace.readingSeconds());
		duration.setTooltip(Tooltip.create(label("cycleHint")));
		addRenderableWidget(duration);
		text(label(adaptive ? "paceProtect" : "paceAfter"), 140);
		text(failed || mod.learning.unreadable() ? label("learningError") : label("repeatHint", mod.environmentKeys.repeatKey()), 173);
		footer();
	}
}
