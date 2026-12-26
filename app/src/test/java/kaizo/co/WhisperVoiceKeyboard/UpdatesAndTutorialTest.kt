package kaizo.co.WhisperVoiceKeyboard

import kaizo.co.WhisperVoiceKeyboard.Tutorial.Event
import kaizo.co.WhisperVoiceKeyboard.Tutorial.Step
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatesAndTutorialTest {
    @Test
    fun versionsCompareAsNumbers() {
        assertTrue(Updates.isNewer("v1.1", "1.0"))
        assertTrue(Updates.isNewer("v1.0.1", "1.0"))
        assertTrue(Updates.isNewer("v2.0", "1.9.9"))
        assertFalse(Updates.isNewer("v1.0", "1.0"))
        assertFalse(Updates.isNewer("v0.9", "1.0"))
        assertFalse(Updates.isNewer("junk", "1.0"))
    }

    @Test
    fun theDrawerStepIsThereOnlyWhenTheKeyIs() {
        Tutorial.start(withDrawer = true)
        assertTrue(Step.DRAWER in Tutorial.steps)
        Tutorial.saw(Event.TAP_START); Tutorial.saw(Event.TAP_STOP)
        Tutorial.saw(Event.TAP_START); Tutorial.saw(Event.CANCEL_BUTTON)
        Tutorial.saw(Event.HOLD_START); Tutorial.saw(Event.HOLD_STOP)
        Tutorial.saw(Event.HOLD_START); Tutorial.saw(Event.HOLD_CANCEL)
        Tutorial.saw(Event.UNDO)
        assertEquals(Step.DRAWER, Tutorial.step)
        Tutorial.saw(Event.DRAWER_OPEN); Tutorial.saw(Event.DRAWER_CLOSE)
        assertEquals(Step.FLICK, Tutorial.step)
        Tutorial.start(withDrawer = false)
        assertFalse(Step.DRAWER in Tutorial.steps)
    }

    @Test
    fun theTutorialWalksItsSteps() {
        Tutorial.start()
        assertEquals(Step.TAP, Tutorial.step)
        Tutorial.saw(Event.TAP_START); Tutorial.saw(Event.TAP_STOP)
        assertEquals(Step.TAP_CANCEL, Tutorial.step)
        Tutorial.saw(Event.TAP_START); Tutorial.saw(Event.TAP_STOP) // wrong second half: start over
        assertEquals(Step.TAP_CANCEL, Tutorial.step)
        Tutorial.saw(Event.TAP_START); Tutorial.saw(Event.CANCEL_BUTTON)
        assertEquals(Step.HOLD, Tutorial.step)
        Tutorial.saw(Event.HOLD_START); Tutorial.saw(Event.HOLD_STOP)
        Tutorial.saw(Event.HOLD_START); Tutorial.saw(Event.HOLD_CANCEL)
        Tutorial.saw(Event.UNDO)
        assertEquals(Step.FLICK, Tutorial.step)
        Tutorial.saw(Event.FLICK_KEYBOARD)
        assertEquals(Step.SETTINGS, Tutorial.step)
        Tutorial.saw(Event.HOLD_SETTINGS)
        assertEquals(Step.DONE, Tutorial.step)
        Tutorial.stop()
        Tutorial.saw(Event.TAP_START)
        assertFalse(Tutorial.active)
    }

    @Test
    fun theReleaseFileForThisCopyIsTheOneWithOrWithoutTheModel() {
        val withModel = Updates.Asset("jargon-1.4.apk", 54_000_000, "https://x/jargon-1.4.apk", "aa")
        val without = Updates.Asset("jargon-1.4-nomodel.apk", 15_000_000, "https://x/jargon-1.4-nomodel.apk", "bb")
        val r = Updates.Result("v1.4", "https://x", listOf(without, withModel))
        assertEquals("jargon-1.4.apk", Updates.assetFor(r, bundled = true)?.name)
        assertEquals("jargon-1.4-nomodel.apk", Updates.assetFor(r, bundled = false)?.name)
        assertEquals(null, Updates.assetFor(Updates.Result("v1.4", "https://x"), bundled = true))
        // what was stored survives the round trip
        val back = Updates.parseAssets(Updates.storeAssets(listOf(withModel, without)))
        assertEquals(listOf("jargon-1.4.apk", "jargon-1.4-nomodel.apk"), back.map { it.name })
        assertEquals(54_000_000L, back[0].size)
        assertEquals("bb", back[1].sha256)
    }
}
