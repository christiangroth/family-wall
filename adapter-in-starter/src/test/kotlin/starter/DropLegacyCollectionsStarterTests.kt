package de.chrgroth.familywall.adapter.`in`.starter

import com.mongodb.client.ListCollectionNamesIterable
import com.mongodb.client.MongoClient
import com.mongodb.client.MongoCollection
import com.mongodb.client.MongoCursor
import com.mongodb.client.MongoDatabase
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.bson.Document
import org.junit.jupiter.api.Test

class DropLegacyCollectionsStarterTests {

  private val mongoClient: MongoClient = mockk()
  private val database: MongoDatabase = mockk()
  private val starter = DropLegacyCollectionsStarter(mongoClient, "test-db")

  init {
    every { mongoClient.getDatabase("test-db") } returns database
  }

  @Test
  fun `drops all existing legacy collections and leaves other collections untouched`() {
    val existing = DropLegacyCollectionsStarter.LEGACY_COLLECTIONS + listOf("app_user", "project")
    every { database.listCollectionNames() } returns collectionNames(existing)
    val droppedCollections = mutableMapOf<String, MongoCollection<Document>>()
    existing.forEach { name ->
      val collection = mockk<MongoCollection<Document>>(relaxed = true)
      droppedCollections[name] = collection
      every { database.getCollection(name) } returns collection
    }

    starter.execute()

    DropLegacyCollectionsStarter.LEGACY_COLLECTIONS.forEach { name ->
      verify(exactly = 1) { droppedCollections.getValue(name).drop() }
    }
    verify(exactly = 0) { database.getCollection("app_user") }
    verify(exactly = 0) { database.getCollection("project") }
    assertThat(starter.id).isEqualTo("2026-12-drop-legacy-collections")
  }

  @Test
  fun `is idempotent when legacy collections do not exist`() {
    every { database.listCollectionNames() } returns collectionNames(listOf("app_user", "project"))

    starter.execute()

    DropLegacyCollectionsStarter.LEGACY_COLLECTIONS.forEach { name ->
      verify(exactly = 0) { database.getCollection(name) }
    }
  }

  @Test
  fun `drops only the subset of legacy collections that still exist`() {
    every { database.listCollectionNames() } returns collectionNames(listOf("family", "working_hours", "app_user"))
    val familyCollection = mockk<MongoCollection<Document>>(relaxed = true)
    val workingHoursCollection = mockk<MongoCollection<Document>>(relaxed = true)
    every { database.getCollection("family") } returns familyCollection
    every { database.getCollection("working_hours") } returns workingHoursCollection

    starter.execute()

    verify(exactly = 1) { familyCollection.drop() }
    verify(exactly = 1) { workingHoursCollection.drop() }
    verify(exactly = 0) { database.getCollection("family_calendar") }
    verify(exactly = 0) { database.getCollection("calendar_event") }
    verify(exactly = 0) { database.getCollection("freestyle_plan") }
    verify(exactly = 0) { database.getCollection("personal_calendar") }
  }

  private fun collectionNames(names: List<String>): ListCollectionNamesIterable {
    val iterator = names.iterator()
    val cursor: MongoCursor<String> = mockk(relaxed = true)
    every { cursor.hasNext() } answers { iterator.hasNext() }
    every { cursor.next() } answers { iterator.next() }
    val iterable: ListCollectionNamesIterable = mockk()
    every { iterable.iterator() } returns cursor
    return iterable
  }
}
