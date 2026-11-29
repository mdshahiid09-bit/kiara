package com.flexiblesoftware.kiara

import com.flexiblesoftware.kiara.data.prefs.AttitudeResponseMode
import com.flexiblesoftware.kiara.data.prefs.KiaraSettingsState
import com.flexiblesoftware.kiara.domain.persona.PersonaCatalog
import com.flexiblesoftware.kiara.domain.persona.SystemPromptBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonaAndPromptTest {
    @Test
    fun catalogHasExactly100PresetsIncludingCaringGirlfriend() {
        assertEquals(100, PersonaCatalog.allPersonas.size)
        assertTrue(PersonaCatalog.allPersonas.any { it.category == "Caring Girlfriend" })
    }

    @Test
    fun defaultSystemPromptUsesHinglishFeminineAndAttitudeMode() {
        val settings = KiaraSettingsState(attitudeResponseMode = AttitudeResponseMode.SASSY_CLAPBACK.name)
        val prompt = SystemPromptBuilder.build(settings, emptyList(), emptyList())
        assertTrue(prompt.contains("Hinglish"))
        assertTrue(prompt.contains("feminine", ignoreCase = true))
        assertTrue(prompt.contains("clap back", ignoreCase = true))
    }
}
