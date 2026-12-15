package com.plortinus.comprehensibleinput.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.LoggerFactory;

enum CaptionPosition {
	TOP_LEFT(0, false), TOP_CENTER(1, false), TOP_RIGHT(2, false),
	BOTTOM_LEFT(0, true), BOTTOM_CENTER(1, true), BOTTOM_RIGHT(2, true);

	private static final Path FILE = FabricLoader.getInstance().getConfigDir()
			.resolve("comprehensible-input/caption-position.txt");
	final int column;
	final boolean bottom;

	CaptionPosition(int column, boolean bottom) {
		this.column = column;
		this.bottom = bottom;
	}

	int centerX(int screenWidth, int halfWidth) {
		int offset = Math.max(0, screenWidth / 2 - halfWidth - 8);
		return screenWidth / 2 + (column - 1) * offset;
	}

	int topY(int screenHeight, int cardHeight) {
		// Reserve room for the hotbar, health and armor on the lower row.
		return bottom ? Math.max(8, screenHeight - 58 - cardHeight) : 8;
	}

	String key() {
		return name().toLowerCase(Locale.ROOT);
	}

	static CaptionPosition load() {
		if (Files.exists(FILE)) {
			try {
				return valueOf(Files.readString(FILE).strip().toUpperCase(Locale.ROOT));
			} catch (IOException | IllegalArgumentException e) {
				LoggerFactory.getLogger(CaptionPosition.class).warn("Unable to read caption position", e);
			}
		}
		return TOP_CENTER;
	}

	boolean save() {
		try {
			Files.createDirectories(FILE.getParent());
			Files.writeString(FILE, key());
			return true;
		} catch (IOException e) {
			LoggerFactory.getLogger(CaptionPosition.class).warn("Unable to save caption position", e);
			return false;
		}
	}
}
