package io.github.rayzordragon.recipecatalog.platform

import io.github.rayzordragon.recipecatalog.recipeLink
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSURL
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene
import platform.UIKit.popoverPresentationController

/** [ShareService] for iOS. [baseUrl] is where the recipes' web pages are. */
class IosShareService(private val baseUrl: String) : ShareService {

    // iOS makes its preview and an email's subject from the web page itself, so it needs no title.
    override fun shareRecipe(recipeId: String, title: String) {
        val link = NSURL.URLWithString(recipeLink(baseUrl, recipeId)) ?: return
        val screen = topScreen() ?: return
        val sheet = UIActivityViewController(activityItems = listOf(link), applicationActivities = null)
        sheet.pointAtTopCorner(screen)
        screen.presentViewController(sheet, animated = true, completion = null)
    }

    /** An iPad shows the sheet as a bubble and stops the app if it isn't told where. The Share button is in the top corner. */
    @OptIn(ExperimentalForeignApi::class)
    private fun UIActivityViewController.pointAtTopCorner(screen: UIViewController) {
        val popover = popoverPresentationController ?: return
        val width = screen.view.bounds.useContents { size.width }
        val top = screen.view.safeAreaInsets.useContents { top }
        popover.sourceView = screen.view
        popover.sourceRect = CGRectMake(width - BUTTON_SIZE, top, BUTTON_SIZE, BUTTON_SIZE)
    }

    private fun topScreen(): UIViewController? {
        val windows = UIApplication.sharedApplication.connectedScenes
            .filterIsInstance<UIWindowScene>()
            .flatMap { it.windows.filterIsInstance<UIWindow>() }
        var screen = (windows.firstOrNull { it.isKeyWindow() } ?: windows.firstOrNull())?.rootViewController
        while (true) screen = screen?.presentedViewController ?: return screen
    }

    private companion object {
        const val BUTTON_SIZE = 48.0
    }
}
