package com.example.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.KathaReelDatabase
import com.example.data.local.RoomProjectRepository
import com.example.domain.model.AspectRatioPreset
import com.example.domain.model.HindiDialect
import com.example.domain.model.TransitionType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoomProjectRepositoryRobolectricTest {

    private lateinit var database: KathaReelDatabase
    private lateinit var repository: RoomProjectRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, KathaReelDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = RoomProjectRepository(context, database.projectDao())
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `starter project persists and deserializes slides, dialect, and music accurately`() = runTest {
        val created = repository.createStarterProject()
        val fetched = repository.getProjectById(created.id)

        assertNotNull(fetched)
        assertEquals(created.name, fetched!!.name)
        assertEquals(3, fetched.slides.size)
        assertEquals(TransitionType.KEN_BURNS_ZOOM, fetched.slides[0].transition)
        assertEquals(HindiDialect.KHADI_BOLI, fetched.voiceover.dialect)

        // Update project and verify reactive observeProjects Flow
        val updated = fetched.copy(
            aspectRatio = AspectRatioPreset.YOUTUBE_LANDSCAPE,
            voiceover = fetched.voiceover.copy(
                dialect = HindiDialect.AWADHI,
                waveformPeaks = listOf(0.2f, 0.8f, 0.5f)
            )
        )
        repository.saveProject(updated)

        val all = repository.observeProjects().first()
        assertEquals(1, all.size)
        assertEquals(AspectRatioPreset.YOUTUBE_LANDSCAPE, all.first().aspectRatio)
        assertEquals(HindiDialect.AWADHI, all.first().voiceover.dialect)
        assertEquals(3, all.first().voiceover.waveformPeaks.size)

        repository.deleteProject(created.id)
        assertNull(repository.getProjectById(created.id))
    }
}
