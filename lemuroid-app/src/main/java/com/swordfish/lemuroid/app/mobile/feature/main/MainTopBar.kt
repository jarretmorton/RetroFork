package com.swordfish.lemuroid.app.mobile.feature.main

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomAppBarDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import com.swordfish.lemuroid.BuildConfig
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.settings.savesync.tokenExpiryText
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LauncherIcon
import com.swordfish.lemuroid.common.displayToast
import timber.log.Timber
import kotlin.math.roundToInt

/** The banner's height, which the splash also needs to know. */
const val BANNER_HEIGHT_DP = 58

private const val LATEST_RELEASE_URL = "https://github.com/jarretmorton/RetroFork/releases/tag/latest"

private val ICON_SIZE = 36.dp
private val BUTTON_SIZE = 44.dp
private val GLYPH_SIZE = 20.dp

/** The common 12, and what it may shrink to where the buttons leave too little room. */
private val TAGLINE_SIZES = listOf(12.dp, 11.5.dp, 11.dp, 10.5.dp, 10.dp)

/** How tall a capital is, as a share of the text size. Roboto's, and close in most typefaces. */
private const val CAP_HEIGHT = 0.711f

/**
 * The banner RockID, Addonaut, AtomiTron and AlphaBrick have, at the same sizes: the app's icon,
 * name, version and tagline on the left, the pages on the right, settings last.
 *
 * It replaced a bottom bar drawn as a controller's face. That bar took 80dp out of what a clip-on
 * pad leaves of the screen, which is a whole row of games.
 */
@Composable
fun MainTopBar(
    currentRoute: MainRoute,
    navController: NavHostController,
    mainUIState: MainViewModel.UiState,
) {
    Column {
        Banner(
            currentRoute = currentRoute,
            onNavigate = { navController.navigateToPage(currentRoute, it) },
        )

        mainUIState.tokenExpires?.let { expires ->
            TokenExpiryStrip(expires, onClick = { navController.openSaveSync(currentRoute) })
        }

        AnimatedVisibility(mainUIState.operationInProgress) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
    }
}

/** Pressing the button of the page you are on does nothing; from a page inside it, it goes up. */
private fun NavController.navigateToPage(
    currentRoute: MainRoute,
    destination: MainRoute,
) {
    if (currentRoute == destination) return

    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id)
        launchSingleTop = true
    }
}

private fun NavController.openSaveSync(currentRoute: MainRoute) {
    if (currentRoute == MainRoute.SETTINGS_SAVE_SYNC) return
    navigate(MainRoute.SETTINGS_SAVE_SYNC.route) { launchSingleTop = true }
}

/** On every page from a week before the GitHub token expires, until there is a new date. */
@Composable
internal fun TokenExpiryStrip(
    expires: Long,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
    ) {
        Text(
            text = "${stringResource(R.string.github_sync)}: ${tokenExpiryText(expires)}",
            style = MaterialTheme.typography.bodyMedium,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .wrapContentHeight()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Banner(
    currentRoute: MainRoute,
    onNavigate: (MainRoute) -> Unit,
) {
    Surface(
        color = BottomAppBarDefaults.containerColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            modifier =
                Modifier
                    .windowInsetsPadding(TopAppBarDefaults.windowInsets)
                    .fillMaxWidth()
                    .height(BANNER_HEIGHT_DP.dp)
                    .padding(start = 16.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Brand(currentRoute, modifier = Modifier.weight(1f).padding(end = 2.dp))
            MainNavigationRoutes.entries.forEach { page ->
                BannerButton(
                    page = page,
                    selected = currentRoute.root == page.route,
                    onClick = { onNavigate(page.route) },
                )
            }
        }
    }
}

/** Tapping the icon, name or version opens the latest release, as in DroidWidgets. */
@Composable
private fun Brand(
    currentRoute: MainRoute,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    Box(modifier = modifier) {
        Row(
            modifier =
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(
                        onClickLabel = stringResource(R.string.banner_see_latest_version),
                        role = Role.Button,
                        onClick = { openLatestRelease(context) },
                    )
                    .fillMaxHeight(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BannerIcon(currentRoute)
            Spacer(modifier = Modifier.width(10.dp))
            BannerWords()
        }
    }
}

/** The release's title has the latest build number, to compare with the version in the banner. */
private fun openLatestRelease(context: Context) {
    val view =
        Intent(Intent.ACTION_VIEW, Uri.parse(LATEST_RELEASE_URL))
            .addCategory(Intent.CATEGORY_BROWSABLE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    // Only a browser opens a web link with no site in it. Without this, the GitHub app could take it.
    view.selector = Intent(Intent.ACTION_VIEW, Uri.parse("https://")).addCategory(Intent.CATEGORY_BROWSABLE)

    try {
        context.startActivity(view)
    } catch (e: ActivityNotFoundException) {
        Timber.w(e, "Nothing on this device opens %s", LATEST_RELEASE_URL)
        (context as? Activity)?.displayToast(R.string.banner_no_browser)
    }
}

/**
 * Whichever icon is on the home screen, cut to the tile a launcher would show.
 *
 * Drawn from the adaptive icon's own layers: `painterResource` cannot load an adaptive icon. The
 * layers are 108 units with the middle 72 visible, hence half as big again as the tile.
 */
@Composable
private fun BannerIcon(currentRoute: MainRoute) {
    val context = LocalContext.current
    // Re-read on every page change, because settings is where it can be switched.
    val icon = remember(currentRoute) { LauncherIcon.current(context) }
    val (background, foreground) =
        when (icon) {
            LauncherIcon.DARK -> R.color.ic_retrofork_bg_dark to R.drawable.ic_retrofork_fg_dark
            LauncherIcon.LIGHT -> R.color.ic_retrofork_bg_light to R.drawable.ic_retrofork_fg_light
        }

    Box(
        modifier =
            Modifier
                .size(ICON_SIZE)
                .clip(RoundedCornerShape(8.dp))
                .background(colorResource(background)),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(foreground),
            contentDescription = null,
            modifier = Modifier.requiredSize(ICON_SIZE * 1.5f),
        )
    }
}

/**
 * Name, version and tagline, lined up with the icon: the name's capitals start level with its top
 * and the tagline ends just above its bottom.
 *
 * The tagline shrinks a little to fit, as it must on a 384dp phone. What still does not fit is left
 * out rather than cut short, the tagline first and then the version, and without a tagline the name
 * sits in the middle of the icon. The words are sized in dp, so they do not grow with the
 * phone's text size: they have to fit the icon beside them.
 */
@Composable
private fun BannerWords(modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier = modifier) {
        val tagline = stringResource(R.string.app_tagline)
        BannerWords(tagline, taglineSize(tagline, maxWidth))
    }
}

/** The largest size [tagline] fits [width] at, or the smallest allowed if none does. */
@Composable
private fun taglineSize(
    tagline: String,
    width: Dp,
): Dp {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current

    return remember(tagline, width, density) {
        TAGLINE_SIZES.firstOrNull { size ->
            with(density) {
                val style = TextStyle(fontSize = size.toSp())
                measurer.measure(tagline, style, softWrap = false, maxLines = 1).size.width <= width.roundToPx()
            }
        } ?: TAGLINE_SIZES.last()
    }
}

@Composable
private fun BannerWords(
    taglineText: String,
    taglineSize: Dp,
) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant

    Layout(
        content = {
            BannerWord(stringResource(R.string.lemuroid_name), 24.dp, FontWeight.Bold)
            // Both builds are the same app on the same phone, so the suffix is only in About.
            val version = BuildConfig.VERSION_NAME.removeSuffix("-debug")
            BannerWord(stringResource(R.string.settings_version, version), 11.dp, color = quiet)
            BannerWord(taglineText, taglineSize, color = quiet)
        },
    ) { measurables, constraints ->
        val (name, version, tagline) = measurables.map { it.measure(Constraints()) }
        val gap = 5.dp.roundToPx()
        val height = ICON_SIZE.roundToPx()
        val capitals = (24.dp.toPx() * CAP_HEIGHT).roundToInt()

        val showTagline = tagline.width <= constraints.maxWidth
        val showVersion = name.width + gap + version.width <= constraints.maxWidth
        val nameBaseline = if (showTagline) capitals else (height + capitals) / 2

        val width =
            maxOf(
                if (showVersion) name.width + gap + version.width else name.width,
                if (showTagline) tagline.width else 0,
            ).coerceAtMost(constraints.maxWidth)

        layout(width, height) {
            name.place(0, nameBaseline - name[FirstBaseline])
            if (showVersion) {
                version.place(name.width + gap, nameBaseline - version[FirstBaseline])
            }
            if (showTagline) {
                tagline.place(0, height - 2.dp.roundToPx() - tagline[FirstBaseline])
            }
        }
    }
}

@Composable
private fun BannerWord(
    text: String,
    size: Dp,
    weight: FontWeight = FontWeight.Normal,
    color: Color = Color.Unspecified,
) {
    Text(
        text = text,
        style = TextStyle(fontSize = with(LocalDensity.current) { size.toSp() }, fontWeight = weight),
        color = color,
        maxLines = 1,
        softWrap = false,
    )
}

@Composable
private fun BannerButton(
    page: MainNavigationRoutes,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colours = MaterialTheme.colorScheme

    Box(
        modifier =
            Modifier
                .size(BUTTON_SIZE)
                .clip(RoundedCornerShape(12.dp))
                .background(if (selected) colours.primaryContainer else Color.Transparent)
                .selectable(selected = selected, role = Role.Tab, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = page.icon,
            contentDescription = stringResource(page.titleId),
            tint = if (selected) colours.onPrimaryContainer else colours.onSurfaceVariant,
            modifier = Modifier.size(GLYPH_SIZE),
        )
    }
}
