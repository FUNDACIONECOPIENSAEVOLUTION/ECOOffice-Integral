package org.ecopiensa.ecooffice
import org.junit.Assert.*
import org.junit.Test
class ScanCropTest {
 @Test fun unchanged(){assertEquals(ScanCrop(0,0,100,200),scanCrop(100,200,0f,0f,0f,0f))}
 @Test fun trims(){assertEquals(ScanCrop(10,20,70,140),scanCrop(100,200,.1f,.1f,.2f,.2f))}
 @Test fun bounded(){val r=scanCrop(1,1,.4f,.4f,.4f,.4f);assertEquals(1,r.width);assertEquals(1,r.height)}
 @Test(expected=IllegalArgumentException::class) fun rejectsInvalid(){scanCrop(100,100,Float.NaN,0f,0f,0f)}
}
