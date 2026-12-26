package com.oyunyama.patcher

import android.view.View
import android.widget.AutoCompleteTextView
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.chip.Chip
import com.google.android.material.materialswitch.MaterialSwitch
import com.oyunyama.patcher.core.ProjectStorage
import com.oyunyama.patcher.ui.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlertDialog
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MainActivityRobolectricTest {

    @Test
    @Config(sdk = [24])
    fun launchesCleanlyOnApi24MinSdk() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        assertNotNull(activity.findViewById(R.id.panelTranslate))
        assertNotNull(activity.findViewById(R.id.btnPs5Adapt))
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.emptyState).visibility)
        assertTrue(!activity.findViewById<Button>(R.id.btnTranslateAll).isEnabled)
        assertTrue(!activity.findViewById<Button>(R.id.btnPs5Adapt).isEnabled)
        controller.pause().stop().destroy()
    }

    @Test
    fun loadsSampleJsonAndSrtAndFiltersEntries() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()

        activity.findViewById<Button>(R.id.btnSampleJson).performClick()
        ShadowLooper.idleMainLooper()

        val rv = activity.findViewById<RecyclerView>(R.id.rvEntries)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.listContainer).visibility)
        assertTrue("Expected sample JSON entries", (rv.adapter?.itemCount ?: 0) >= 8)
        assertTrue(activity.findViewById<Button>(R.id.btnTranslateAll).isEnabled)
        assertTrue(activity.findViewById<Button>(R.id.btnPs5Adapt).isEnabled)
        assertEquals("sample_rpg_en.json", activity.findViewById<TextView>(R.id.tvFileName).text.toString())

        // Filter to placeholder entries only
        activity.findViewById<Chip>(R.id.chipPlaceholders).performClick()
        ShadowLooper.idleMainLooper()
        val placeholderCount = rv.adapter?.itemCount ?: 0
        assertTrue("Expected entries with placeholders", placeholderCount in 1..7)

        // Search filter
        activity.findViewById<Chip>(R.id.chipAll).performClick()
        activity.findViewById<EditText>(R.id.etSearch).setText("Potion")
        ShadowLooper.idleMainLooper()
        assertTrue("Search should narrow results", (rv.adapter?.itemCount ?: 0) in 1..3)

        // Switch to sample SRT
        activity.findViewById<Button>(R.id.btnSampleSrt).performClick()
        ShadowLooper.idleMainLooper()
        assertEquals("intro_cutscene_en.srt", activity.findViewById<TextView>(R.id.tvFileName).text.toString())
        assertEquals(3, rv.adapter?.itemCount)

        // Persistence across activity recreation
        val storage = ProjectStorage(activity)
        assertNotNull(storage.loadActiveProject())
        assertEquals("intro_cutscene_en.srt", storage.loadActiveProject()?.fileName)

        controller.pause().stop().destroy()
    }

    @Test
    fun editDialogAndPs5AdaptDialogWorkEndToEnd() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()

        // Load sample JSON and manually measure/layout RecyclerView so item views exist
        activity.findViewById<Button>(R.id.btnSampleJson).performClick()
        ShadowLooper.idleMainLooper()
        val rv = activity.findViewById<RecyclerView>(R.id.rvEntries)
        rv.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.AT_MOST)
        )
        rv.layout(0, 0, 1080, 1920)

        val firstItem = rv.findViewHolderForAdapterPosition(0)?.itemView
        assertNotNull("First RecyclerView row should be rendered", firstItem)
        firstItem!!.performClick()
        ShadowLooper.idleMainLooper()

        val editDialog = ShadowAlertDialog.getLatestDialog() as? AlertDialog
        assertNotNull("Edit dialog should open", editDialog)
        val targetInput = editDialog!!.findViewById<EditText>(R.id.etDialogTarget)
        assertNotNull(targetInput)
        targetInput!!.setText("Devam etmek için [E] bas ve Masaüstüne çık!")
        editDialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        ShadowLooper.idleMainLooper()

        // Verify stats updated (1/N)
        val statsText = activity.findViewById<TextView>(R.id.tvStats).text.toString()
        assertTrue("Expected stats to show 1 translated entry, got: $statsText", statsText.startsWith("1/"))

        // Open PS5 / Console Adapt dialog and run adaptation
        activity.findViewById<Button>(R.id.btnPs5Adapt).performClick()
        ShadowLooper.idleMainLooper()
        val ps5Dialog = ShadowAlertDialog.getLatestDialog() as? AlertDialog
        assertNotNull("PS5 Adapt dialog should open", ps5Dialog)
        ps5Dialog!!.findViewById<MaterialSwitch>(R.id.switchConvertKeys)!!.isChecked = true
        ps5Dialog.findViewById<MaterialSwitch>(R.id.switchWrapLines)!!.isChecked = true
        ps5Dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        ShadowLooper.idleMainLooper()

        // Report dialog should appear with DualSense conversion + PC-only warning
        val reportDialog = ShadowAlertDialog.getLatestDialog() as? AlertDialog
        assertNotNull("PS5 report dialog should appear", reportDialog)
        val reportMsg = reportDialog!!.findViewById<TextView>(android.R.id.message)?.text?.toString().orEmpty()
        assertTrue("Report should count DualSense replacement: $reportMsg", reportMsg.contains("DualSense tuş dönüşümü: 1"))
        assertTrue("Report should flag PC-only term: $reportMsg", reportMsg.contains("Masaüstüne çık"))
        reportDialog.getButton(AlertDialog.BUTTON_NEGATIVE).performClick()

        // Verify adapted text was saved back into project
        val saved = ProjectStorage(activity).loadActiveProject()
        assertTrue(saved!!.entries[0].translated.contains("[✕]"))

        controller.pause().stop().destroy()
    }

    @Test
    fun navigationTabsGlossaryAndSettingsPersist() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        val nav = activity.findViewById<BottomNavigationView>(R.id.bottomNav)

        // Glossary tab: add a term
        nav.selectedItemId = R.id.nav_glossary
        ShadowLooper.idleMainLooper()
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.panelGlossary).visibility)
        val rvGlossary = activity.findViewById<RecyclerView>(R.id.rvGlossary)
        val initialCount = rvGlossary.adapter?.itemCount ?: 0

        activity.findViewById<Button>(R.id.btnAddGlossary).performClick()
        ShadowLooper.idleMainLooper()
        val gDialog = ShadowAlertDialog.getLatestDialog() as? AlertDialog
        assertNotNull(gDialog)
        gDialog!!.findViewById<EditText>(R.id.etGlossarySrc)!!.setText("Boss Fight")
        gDialog.findViewById<EditText>(R.id.etGlossaryDst)!!.setText("Bölüm Sonu Savaşı")
        gDialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        ShadowLooper.idleMainLooper()
        assertEquals(initialCount + 1, rvGlossary.adapter?.itemCount)

        // Settings tab: change language & save
        nav.selectedItemId = R.id.nav_settings
        ShadowLooper.idleMainLooper()
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.panelSettings).visibility)
        activity.findViewById<EditText>(R.id.etSourceLang).setText("ja")
        activity.findViewById<EditText>(R.id.etTargetLang).setText("tr")
        activity.findViewById<EditText>(R.id.etBatchSize).setText("12")
        activity.findViewById<AutoCompleteTextView>(R.id.actEngine).setText("Google Gemini API", false)
        activity.findViewById<Button>(R.id.btnSaveSettings).performClick()
        ShadowLooper.idleMainLooper()

        val savedSettings = ProjectStorage(activity).loadSettings()
        assertEquals("ja", savedSettings.sourceLang)
        assertEquals(12, savedSettings.batchSize)
        assertTrue(activity.findViewById<TextView>(R.id.tvEngineBadge).text.toString().contains("JA → TR"))

        controller.pause().stop().destroy()
    }
}
