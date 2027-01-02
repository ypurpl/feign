package purpl.feign.ui

import kotlinx.serialization.serializer
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.reflect.typeOf

/**
 * Nav3's `rememberNavKey` saves the back stacks through NavKeySerializer,
 * which resolves keys via the *runtime* `serializer(Type)`/`serializer(KType)`
 * lookups. Without the serialization compiler plugin that fails on first
 * composition with "Serializer for class 'Home' is not found" and the app
 * dies at startup.
 *
 * The reified `serializer<Home>()` would NOT catch this: the plugin rewrites
 * it into a direct call to the synthetic `Home.serializer()` method, skipping
 * the runtime lookup entirely.
 */
class NavKeysTest {
    @Test
    fun homeKeyResolvesAtRuntime() {
        assertTrue(serializer(Home::class.java).descriptor.serialName.endsWith(".Home"))
        assertTrue(serializer(typeOf<Home>()).descriptor.serialName.endsWith(".Home"))
    }

    @Test
    fun tripKeyResolvesAtRuntime() {
        assertTrue(serializer(Trip::class.java).descriptor.serialName.endsWith(".Trip"))
        assertTrue(serializer(typeOf<Trip>()).descriptor.serialName.endsWith(".Trip"))
    }

    @Test
    fun settingsKeyResolvesAtRuntime() {
        assertTrue(serializer(Settings::class.java).descriptor.serialName.endsWith(".Settings"))
        assertTrue(serializer(typeOf<Settings>()).descriptor.serialName.endsWith(".Settings"))
    }
}