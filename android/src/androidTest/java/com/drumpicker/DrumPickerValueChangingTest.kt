package com.drumpicker

import android.os.SystemClock
import android.view.MotionEvent
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DrumPickerValueChangingTest {
  private fun waitForSelectedIndex(
    scenario: ActivityScenario<TestActivity>,
    expected: Int,
    timeoutMs: Long = 5000,
  ) {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (System.currentTimeMillis() < deadline) {
      val latch = CountDownLatch(1)
      var selectedIndex = -1
      scenario.onActivity { activity ->
        activity.picker.post {
          selectedIndex = activity.picker.selectedIndexForTesting()
          latch.countDown()
        }
      }
      if (latch.await(1, TimeUnit.SECONDS) && selectedIndex == expected) {
        return
      }
      Thread.sleep(50)
    }
    throw AssertionError("picker did not reach index $expected")
  }

  @Test
  fun tapToScrollAnimationDoesNotEmitValueChanging() {
    ActivityScenario.launch(TestActivity::class.java).use { scenario ->
      scenario.onActivity { activity ->
        activity.picker.setEnableScrollByTapOnItemProp(true)
        activity.picker.setSelectedIndexProp(1)
        activity.picker.requestLayout()
      }
      waitForSelectedIndex(scenario, 1)

      val emitted = CopyOnWriteArrayList<Int>()
      scenario.onActivity { activity ->
        activity.picker.setOnValueChangingEnabledProp(true)
        activity.picker.valueChangingListenerForTesting = { emitted.add(it) }
        activity.picker.testingPerformItemTap(5)
      }
      waitForSelectedIndex(scenario, 5)
      InstrumentationRegistry.getInstrumentation().waitForIdleSync()

      assertEquals(
        "tap-driven animation must not emit onValueChanging",
        emptyList<Int>(),
        emitted,
      )
    }
  }

  @Test
  fun userDragEmitsValueChanging() {
    InstrumentationRegistry.getInstrumentation().waitForIdleSync()
    ActivityScenario.launch(TestActivity::class.java).use { scenario ->
      val latch = CountDownLatch(1)
      val emitted = CopyOnWriteArrayList<Int>()
      scenario.onActivity { activity ->
        activity.picker.setOnValueChangingEnabledProp(true)
        activity.picker.valueChangingListenerForTesting = {
          emitted.add(it)
          latch.countDown()
        }
        val picker = activity.picker
        val downTime = SystemClock.uptimeMillis()
        val x = picker.width / 2f
        val startY = picker.height * 0.75f
        val endY = picker.height * 0.25f
        val steps = 12
        val events = mutableListOf(
          MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, x, startY, 0),
        )
        for (i in 1..steps) {
          val y = startY + (endY - startY) * i / steps
          events.add(
            MotionEvent.obtain(
              downTime,
              downTime + i * 16L,
              MotionEvent.ACTION_MOVE,
              x,
              y,
              0,
            ),
          )
        }
        events.add(
          MotionEvent.obtain(
            downTime,
            downTime + steps * 16L + 16L,
            MotionEvent.ACTION_UP,
            x,
            endY,
            0,
          ),
        )
        events.forEach { picker.dispatchTouchEvent(it) }
        events.forEach { it.recycle() }
      }

      assertTrue(
        "dragging the wheel should emit onValueChanging",
        latch.await(5, TimeUnit.SECONDS),
      )
    }
  }
}
