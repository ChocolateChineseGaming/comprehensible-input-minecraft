package com.plortinus.comprehensibleinput;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SystemVoicesTest {
	@Test
	void preservesFullNamesAndDiscoversNewMandarinVoices() {
		String list = """
				Eddy (中文（台湾）)   zh_TW    # 你好
				Sinji    zh_HK    # hello
				New Voice (Premium) zh_CN # 你好
				Another Voice   zh_SG # hello
				Alex en_US # hello
				Yun (Premium)   zh_CN # 你好
				Another Voice   zh_SG # hello
				""";
		assertEquals(List.of("Yun (Premium)", "New Voice (Premium)", "Another Voice", "Eddy (中文（台湾）)"),
				SystemVoices.parse(list));
		assertEquals(List.of(), SystemVoices.parse(""));
	}
}
