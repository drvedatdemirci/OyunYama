package com.oyunyama.patcher.core

object SampleGameFiles {

    val SAMPLE_JSON_NAME = "sample_rpg_en.json"
    val SAMPLE_JSON_CONTENT = """
        {
          "ui": {
            "new_game": "New Game",
            "continue": "Continue",
            "settings": "Settings",
            "save_prompt": "Do you want to Save Game before leaving?"
          },
          "items": {
            "hp_potion": "Health Potion",
            "hp_desc": "Restores %d HP instantly. Press [E] to drink."
          },
          "dialogue": {
            "elder_01": "Welcome, {player}! The northern gate has fallen.",
            "elder_02": "Take this <color=#FFD166>Ancient Blade</color> and open your Quest Log.\nTime is running out.",
            "merchant_01": "Only %1${'$'}d gold coins! Need a Mana Potion?"
          }
        }
    """.trimIndent()

    val SAMPLE_SRT_NAME = "intro_cutscene_en.srt"
    val SAMPLE_SRT_CONTENT = """
        1
        00:00:02,000 --> 00:00:05,500
        Long ago, the sky burned with silent fire.

        2
        00:00:06,200 --> 00:00:10,000
        Only one ranger remembered the old oath.

        3
        00:00:11,000 --> 00:00:14,800
        <i>Hold your shield steady, Commander.</i>
        The gate opens now.
    """.trimIndent()
}
