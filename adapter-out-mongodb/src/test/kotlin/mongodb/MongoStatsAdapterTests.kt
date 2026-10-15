package de.chrgroth.familywall.adapter.out.mongodb

import com.mongodb.MongoCommandException
import com.mongodb.ServerAddress
import com.mongodb.client.ListCollectionNamesIterable
import com.mongodb.client.MongoClient
import com.mongodb.client.MongoCursor
import com.mongodb.client.MongoDatabase
import de.chrgroth.familywall.domain.model.mongoviewer.MongoCollectionStats
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import io.mockk.every
import io.mockk.mockk
import org.assertj.core.api.Assertions.assertThat
import org.bson.BsonDocument
import org.bson.Document
import org.junit.jupiter.api.Test

class MongoStatsAdapterTests {

  private val mongoClient: MongoClient = mockk()
  private val database: MongoDatabase = mockk()
  private val meterRegistry = SimpleMeterRegistry()
  private val adapter = MongoStatsAdapter(
    mongoClient = mongoClient,
    mongoQueryMetrics = MongoQueryMetrics(meterRegistry, SLOW_QUERY_THRESHOLD_MS),
    databaseName = "test-db",
  )

  init {
    every { mongoClient.getDatabase("test-db") } returns database
  }

  @Test
  fun `returns sorted collection stats and records listCollections and collStats as mongodb queries`() {
    every { database.listCollectionNames() } returns collectionNames("b", "a")
    every { database.runCommand(Document("collStats", "a")) } returns Document(mapOf("count" to 1, "size" to 10L))
    every { database.runCommand(Document("collStats", "b")) } returns Document(mapOf("count" to 2, "size" to 20L))

    val stats = adapter.getCollectionStats()

    assertThat(stats).containsExactly(
      MongoCollectionStats(name = "a", documentCount = 1L, size = 10L),
      MongoCollectionStats(name = "b", documentCount = 2L, size = 20L),
    )
    assertThat(timerCount("mongodb.listCollections")).isEqualTo(1L)
    assertThat(timerCount("mongodb.collStats")).isEqualTo(2L)
  }

  @Test
  fun `skips collections whose collStats fails`() {
    every { database.listCollectionNames() } returns collectionNames("a", "b")
    every { database.runCommand(Document("collStats", "a")) } throws MongoCommandException(BsonDocument(), ServerAddress())
    every { database.runCommand(Document("collStats", "b")) } returns Document(mapOf("count" to 2, "size" to 20L))

    val stats = adapter.getCollectionStats()

    assertThat(stats).containsExactly(MongoCollectionStats(name = "b", documentCount = 2L, size = 20L))
    assertThat(timerCount("mongodb.collStats")).isEqualTo(2L)
  }

  private fun timerCount(operation: String) = meterRegistry.find("mongodb.query").tag("operation", operation).timer()?.count()

  private fun collectionNames(vararg names: String): ListCollectionNamesIterable {
    val iterator = names.iterator()
    val cursor: MongoCursor<String> = mockk(relaxed = true)
    every { cursor.hasNext() } answers { iterator.hasNext() }
    every { cursor.next() } answers { iterator.next() }
    val iterable: ListCollectionNamesIterable = mockk()
    every { iterable.iterator() } returns cursor
    return iterable
  }

  companion object {
    private const val SLOW_QUERY_THRESHOLD_MS = 100L
  }
}
