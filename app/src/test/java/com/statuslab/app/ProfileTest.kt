package com.statuslab.app
import org.junit.Assert.*
import org.junit.Test
class ProfileTest {
 @Test fun portrait() = assertEquals(Dimensions(720,1280),fitDimensions(1080,1920,1280))
 @Test fun landscape() = assertEquals(Dimensions(1280,720),fitDimensions(1920,1080,1280))
 @Test fun noUpscaling() = assertEquals(Dimensions(720,1280),fitDimensions(720,1280,1920))
 @Test fun evenDimensions() { val d = fitDimensions(1081,1921,1920); assertEquals(0,d.width%2); assertEquals(0,d.height%2); assertTrue(d.height<=1920) }
 @Test(expected=IllegalArgumentException::class) fun invalidDimensions() { fitDimensions(0,100,1280) }
}
