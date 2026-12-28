@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.example.util

import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGContextSetInterpolationQuality
import platform.CoreGraphics.CGImageRelease
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.CoreGraphics.kCGInterpolationNone
import platform.CoreImage.CIContext
import platform.CoreImage.CIFilter
import platform.CoreImage.createCGImage
import platform.CoreImage.filterWithName
import platform.Foundation.NSData
import platform.Foundation.setValue
import platform.UIKit.UIColor
import platform.UIKit.UIGraphicsBeginImageContextWithOptions
import platform.UIKit.UIGraphicsEndImageContext
import platform.UIKit.UIGraphicsGetCurrentContext
import platform.UIKit.UIGraphicsGetImageFromCurrentImageContext
import platform.UIKit.UIImage
import platform.UIKit.UIImagePNGRepresentation
import platform.UIKit.UIRectFill

private const val SIZE = 600.0

actual fun qrPicture(text: String): ImageBitmap {
    val filter = checkNotNull(CIFilter.filterWithName("CIQRCodeGenerator"))
    filter.setValue(text.encodeToByteArray().toData(), forKey = "inputMessage")
    filter.setValue("L", forKey = "inputCorrectionLevel")
    val dots = checkNotNull(filter.outputImage)
    // The filter gives one pixel for each dot.
    val side = dots.extent.useContents { size.width }
    val small = CIContext().createCGImage(dots, fromRect = dots.extent)
    val edge = SIZE * 3 / (side + 6)
    UIGraphicsBeginImageContextWithOptions(CGSizeMake(SIZE, SIZE), true, 1.0)
    UIColor.whiteColor.setFill()
    UIRectFill(CGRectMake(0.0, 0.0, SIZE, SIZE))
    CGContextSetInterpolationQuality(UIGraphicsGetCurrentContext(), kCGInterpolationNone)
    UIImage(cGImage = small).drawInRect(CGRectMake(edge, edge, SIZE - 2 * edge, SIZE - 2 * edge))
    val picture = UIGraphicsGetImageFromCurrentImageContext()
    UIGraphicsEndImageContext()
    CGImageRelease(small)
    val png: NSData = checkNotNull(picture?.let { UIImagePNGRepresentation(it) })
    return checkNotNull(decodeImage(png.toBytes(), SIZE.toInt()))
}
