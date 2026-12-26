@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.example.util

import platform.CoreGraphics.CGPointMake
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSString
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.writeToFile
import platform.UIKit.NSFontAttributeName
import platform.UIKit.NSForegroundColorAttributeName
import platform.UIKit.UIColor
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIFont
import platform.UIKit.UIFontWeightBold
import platform.UIKit.UIGraphicsPDFRenderer
import platform.UIKit.UIRectFill
import platform.UIKit.drawAtPoint

/** Draws the [page] into a PDF and lets the person choose where to keep it. */
internal fun savePdf(name: String, page: List<PageMark>) {
    val pdf = UIGraphicsPDFRenderer(bounds = CGRectMake(0.0, 0.0, TripsReport.WIDTH.toDouble(), TripsReport.HEIGHT.toDouble()))
        .PDFDataWithActions { sheet ->
            sheet?.beginPage()
            page.forEach(::draw)
        }
    val path = NSTemporaryDirectory() + name
    if (!pdf.writeToFile(path, atomically = true)) return
    val window = UIDocumentPickerViewController(forExportingURLs = listOf(NSURL.fileURLWithPath(path)), asCopy = true)
    frontScreen()?.presentViewController(window, animated = true, completion = null)
}

/** The same grays as on Android. */
private fun colorOf(ink: PageInk): UIColor = when (ink) {
    PageInk.BLACK -> UIColor.blackColor
    PageInk.DARK_GRAY -> UIColor.colorWithWhite(0.267, alpha = 1.0)
    PageInk.LIGHT_GRAY -> UIColor.colorWithWhite(0.8, alpha = 1.0)
    PageInk.WHITE -> UIColor.whiteColor
}

@Suppress("CAST_NEVER_SUCCEEDS")
private fun draw(mark: PageMark) = when (mark) {
    is PageMark.Band -> {
        UIColor.blackColor.setFill()
        UIRectFill(CGRectMake(0.0, 0.0, TripsReport.WIDTH.toDouble(), mark.height.toDouble()))
    }
    is PageMark.Line -> {
        colorOf(PageInk.LIGHT_GRAY).setFill()
        UIRectFill(CGRectMake(mark.fromX.toDouble(), mark.y - 0.5, (mark.toX - mark.fromX).toDouble(), 1.0))
    }
    is PageMark.Words -> {
        val size = mark.style.size.toDouble()
        val font = when {
            mark.style.mono -> UIFont.monospacedSystemFontOfSize(size, weight = UIFontWeightBold)
            mark.style.bold -> UIFont.boldSystemFontOfSize(size)
            else -> UIFont.systemFontOfSize(size)
        }
        // The iPhone draws from the top of the letters, the page counts from the line they stand on.
        (mark.text as NSString).drawAtPoint(
            CGPointMake(mark.x.toDouble(), mark.y - font.ascender),
            withAttributes = mapOf(NSFontAttributeName to font, NSForegroundColorAttributeName to colorOf(mark.style.ink))
        )
    }
}
