package __BASE_PACKAGE__.adapter.`in`.web

import __BASE_PACKAGE__.adapter.`in`.web.HealthSseAdapter
import __BASE_PACKAGE__.domain.model.user.Username
import io.quarkus.test.junit.QuarkusTest
import io.smallrye.mutiny.subscription.Cancellable
import jakarta.inject.Inject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@QuarkusTest
class HealthSseTests {

  @Inject
  lateinit var healthSseService: HealthSseAdapter
}
