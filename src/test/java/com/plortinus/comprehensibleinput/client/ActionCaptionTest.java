package com.plortinus.comprehensibleinput.client;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ActionCaptionTest {
	@Test void aNarrowChestKeepsPinyinWithEachCharacterAndBalancesTheRows() {
		int[] widths = {18, 17, 24, 21, 24, 16, 17, 15};
		assertEquals(List.of(new ActionCaption.Row(0, 4, 80), new ActionCaption.Row(4, 8, 72)),
				ActionCaption.wrap(widths, 105));
		assertEquals(List.of(new ActionCaption.Row(0, 8, 152)), ActionCaption.wrap(widths, 200));
	}

	@Test void wrappingAlwaysAdvancesEvenForAWordWiderThanTheColumn() {
		int[] widths = {9, 17, 15, 20, 7, 18, 11, 23, 16};
		for (int width = 1; width <= 150; width++) {
			int next = 0;
			for (var row : ActionCaption.wrap(widths, width)) {
				assertEquals(next, row.start());
				assertTrue(row.end() > next);
				int sum = 0;
				while (next < row.end()) sum += widths[next++];
				assertEquals(sum, row.width());
				assertTrue(sum <= width || row.end() == row.start() + 1);
			}
			assertEquals(widths.length, next);
		}
	}
}
