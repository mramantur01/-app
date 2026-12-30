package com.example

import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.example.ui.components.showWhole
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.osmdroid.config.Configuration
import org.osmdroid.util.BoundingBox
import org.osmdroid.views.MapView
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A route fitted into a map of any height, down to one line: with too wide margins the map library never came back and the app froze. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LowMapTest {
    @Test fun aRouteFitsIntoAMapOfAnyHeight() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        Configuration.getInstance().userAgentValue = "test"
        val route = BoundingBox(42.8800, 74.6100, 42.8500, 74.5600)
        for (height in listOf(0, 1, 2, 3, 40, 103, 104, 105, 156, 258, 312, 600, 1500)) {
            val map = MapView(context)
            map.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
            map.layout(0, 0, 1080, height)
            map.showWhole(route, 156)
            assertTrue("height $height: zoom ${map.zoomLevelDouble}", map.zoomLevelDouble in 0.0..25.0)
            // High enough for the margins: the whole route is seen.
            if (height >= 600) assertTrue("height $height: ${map.boundingBox}", map.boundingBox.latNorth >= 42.88 && map.boundingBox.latSouth <= 42.85)
        }
    }
}
