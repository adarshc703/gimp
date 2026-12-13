package com.example

import androidx.compose.ui.geometry.Offset
import com.example.gimp.engine.SelectionEngine
import com.example.gimp.model.SelectionShape
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GimpSelectionUnitTest {

  @Test
  fun rectSelectionMaskAndInvertAreAccurate() {
    val rect = SelectionShape.Rect(10f, 10f, 20f, 20f)
    val mask = SelectionEngine.buildMask(rect, 40, 40)
    assertNotNull(mask)
    assertTrue(mask!![12 * 40 + 12])
    assertFalse(mask[5 * 40 + 5])

    val inverted = SelectionEngine.invertSelection(rect, 40, 40)
    val invMask = SelectionEngine.buildMask(inverted, 40, 40)!!
    assertFalse(invMask[12 * 40 + 12])
    assertTrue(invMask[5 * 40 + 5])
  }

  @Test
  fun ellipseSelectionMaskCoversCenterAndExcludesCorners() {
    val ellipse = SelectionShape.Ellipse(10f, 10f, 30f, 30f)
    val mask = SelectionEngine.buildMask(ellipse, 40, 40)!!
    assertTrue(mask[20 * 40 + 20])
    assertFalse(mask[10 * 40 + 10])
    assertFalse(mask[29 * 40 + 29])
  }

  @Test
  fun polygonLassoScanlineRasterizesTriangle() {
    val triangle = SelectionShape.Polygon(
      listOf(Offset(20f, 5f), Offset(35f, 35f), Offset(5f, 35f)),
    )
    val mask = SelectionEngine.buildMask(triangle, 40, 40)!!
    assertTrue(mask[25 * 40 + 20])
    assertFalse(mask[5 * 40 + 5])
    assertEquals(1600, mask.size)
  }
}
