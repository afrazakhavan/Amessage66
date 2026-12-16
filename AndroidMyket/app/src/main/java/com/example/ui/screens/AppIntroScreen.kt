package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Report
import androidx.compose.material.icons.filled.ScheduleSend
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.GppBad
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.components.toPersianDigits
import com.example.ui.theme.LocalExtendedColors
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

private data class IntroFeatureChip(
    val icon: ImageVector,
    val label: String
)

private data class IntroSlideData(
    val badgeFa: String,
    val titleFa: String,
    val subtitleFa: String,
    val primaryIcon: ImageVector,
    val secondaryIconTop: ImageVector,
    val secondaryIconBottom: ImageVector,
    val highlights: List<IntroFeatureChip> = emptyList()
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppIntroScreen(
    onFinishIntro: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val ext = LocalExtendedColors.current
    val scope = rememberCoroutineScope()

    val slides = remember {
        listOf(
            IntroSlideData(
                badgeFa = "سپر هوشمند",
                titleFa = "خداحافظی با پیامک‌های مزاحم",
                subtitleFa = "تبلیغات انبوه و لینک‌های جعلی در لحظه دریافت به‌طور خودکار شناسایی و جدا می‌شوند.",
                primaryIcon = Icons.Filled.Shield,
                secondaryIconTop = Icons.Filled.GppBad,
                secondaryIconBottom = Icons.Filled.AutoAwesome,
                highlights = listOf(
                    IntroFeatureChip(Icons.Filled.GppBad, "تشخیص فیشینگ"),
                    IntroFeatureChip(Icons.Filled.VerifiedUser, "جداسازی تبلیغات")
                )
            ),
            IntroSlideData(
                badgeFa = "صندوق منظم",
                titleFa = "بانکی‌ها، قبوض و رمزهای پویا مرتب",
                subtitleFa = "پیام‌های مهم و فوری در بالای صندوق می‌مانند و کد تایید با یک لمس کپی می‌شود.",
                primaryIcon = Icons.Filled.MarkEmailRead,
                secondaryIconTop = Icons.Filled.Key,
                secondaryIconBottom = Icons.Filled.AccountBalance,
                highlights = listOf(
                    IntroFeatureChip(Icons.Filled.Key, "کپی سریع رمز"),
                    IntroFeatureChip(Icons.Filled.PriorityHigh, "اولویت پیام مهم")
                )
            ),
            IntroSlideData(
                badgeFa = "امنیت و کنترل کامل",
                titleFa = "همه چیز روی گوشی خودتان",
                subtitleFa = "قوانین شخصی بسازید و با قفل اثرانگشت از پیامک‌هایتان محافظت کنید.",
                primaryIcon = Icons.Filled.Lock,
                secondaryIconTop = Icons.Filled.Tune,
                secondaryIconBottom = Icons.Filled.Fingerprint,
                highlights = listOf(
                    IntroFeatureChip(Icons.Filled.Shield, "پردازش ۱۰۰٪ درون‌دستگاهی"),
                    IntroFeatureChip(Icons.Filled.Lock, "قفل پین و اثرانگشت")
                )
            ),
            IntroSlideData(
                badgeFa = "قرنطینه و گزارش مردمی",
                titleFa = "تبلیغات را یک‌جا قرنطینه کنید",
                subtitleFa = "پیامک‌های تبلیغاتی در بخش جداگانه جمع می‌شوند؛ سرشماره مزاحم را گزارش کنید تا پس از بررسی مدیر، برای همه کاربران مسدود شود.",
                primaryIcon = Icons.Filled.Report,
                secondaryIconTop = Icons.Filled.DeleteSweep,
                secondaryIconBottom = Icons.Filled.Shield,
                highlights = listOf(
                    IntroFeatureChip(Icons.Filled.DeleteSweep, "پاکسازی خودکار تبلیغات"),
                    IntroFeatureChip(Icons.Filled.Report, "گزارش سرشماره مزاحم")
                )
            ),
            IntroSlideData(
                badgeFa = "امکانات ویژه",
                titleFa = "پشتیبان‌گیری، ارسال زمان‌بندی و جستجوی پیشرفته",
                subtitleFa = "از پیامک‌های خود نسخه پشتیبان رمزشده بگیرید، پیامک را برای آینده زمان‌بندی کنید و با فیلترهای پیشرفته هر چیزی را پیدا کنید.",
                primaryIcon = Icons.Filled.AutoAwesome,
                secondaryIconTop = Icons.Filled.Backup,
                secondaryIconBottom = Icons.Filled.ScheduleSend,
                highlights = listOf(
                    IntroFeatureChip(Icons.Filled.Backup, "پشتیبان‌گیری رمزشده"),
                    IntroFeatureChip(Icons.Filled.ScheduleSend, "ارسال زمان‌بندی‌شده")
                )
            )
        )
    }

    val pagerState = rememberPagerState(pageCount = { slides.size })
    val currentPage = pagerState.currentPage

    val targetAccent = when (currentPage) {
        0 -> colorScheme.primary
        1 -> colorScheme.tertiary
        2 -> ext.onBankChip
        3 -> colorScheme.secondary
        else -> colorScheme.primary
    }
    val targetAccentContainer = when (currentPage) {
        0 -> colorScheme.primaryContainer
        1 -> colorScheme.tertiaryContainer
        2 -> ext.bankChipBg
        3 -> colorScheme.secondaryContainer
        else -> colorScheme.primaryContainer
    }
    val animatedAccent by animateColorAsState(
        targetValue = targetAccent,
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "intro_accent"
    )
    val animatedContainer by animateColorAsState(
        targetValue = targetAccentContainer,
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "intro_container"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "intro_bg_loop")
    val orbitAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 16000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orbit_angle"
    )
    val pulseProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_progress"
    )
    val floatBob by infiniteTransition.animateFloat(
        initialValue = -6f,
        targetValue = 6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "float_bob"
    )

    Surface(
        modifier = modifier
            .fillMaxSize()
            .testTag("app_intro_screen"),
        color = colorScheme.background
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            animatedContainer.copy(alpha = 0.38f),
                            colorScheme.background,
                            animatedContainer.copy(alpha = 0.14f)
                        )
                    )
                )
                val rad = Math.toRadians(orbitAngle.toDouble())
                val orb1Center = Offset(
                    x = w * 0.24f + (cos(rad) * w * 0.07).toFloat(),
                    y = h * 0.19f + (sin(rad) * h * 0.04).toFloat()
                )
                val orb2Center = Offset(
                    x = w * 0.78f - (sin(rad) * w * 0.06).toFloat(),
                    y = h * 0.48f + (cos(rad) * h * 0.04).toFloat()
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            animatedAccent.copy(alpha = 0.16f),
                            Color.Transparent
                        ),
                        center = orb1Center,
                        radius = w * 0.52f
                    ),
                    radius = w * 0.52f,
                    center = orb1Center
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            animatedContainer.copy(alpha = 0.30f),
                            Color.Transparent
                        ),
                        center = orb2Center,
                        radius = w * 0.46f
                    ),
                    radius = w * 0.46f,
                    center = orb2Center
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 12.dp)
                    .widthIn(max = 560.dp)
                    .align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = animatedContainer.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, animatedAccent.copy(alpha = 0.25f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Shield,
                                contentDescription = null,
                                tint = animatedAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "AMessage • ${toPersianDigits("${currentPage + 1} از ${slides.size}")}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = colorScheme.onSurface
                            )
                        }
                    }

                    TextButton(
                        onClick = onFinishIntro,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("intro_skip_button")
                    ) {
                        Text(
                            text = "رد کردن",
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onSurfaceVariant
                        )
                    }
                }

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) { pageIndex ->
                    val slide = slides[pageIndex]
                    val isCurrent = currentPage == pageIndex
                    val heroScale by animateFloatAsState(
                        targetValue = if (isCurrent) 1f else 0.90f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessLow
                        ),
                        label = "hero_scale_$pageIndex"
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(184.dp)
                                .scale(heroScale),
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val center = Offset(size.width / 2f, size.height / 2f)
                                val baseR = size.minDimension * 0.30f
                                val maxR = size.minDimension * 0.48f
                                val r1 = baseR + (maxR - baseR) * pulseProgress
                                val a1 = (1f - pulseProgress) * 0.42f
                                drawCircle(
                                    color = animatedAccent.copy(alpha = a1),
                                    radius = r1,
                                    center = center,
                                    style = Stroke(width = 2.6.dp.toPx())
                                )
                                val p2 = (pulseProgress + 0.5f) % 1f
                                val r2 = baseR + (maxR - baseR) * p2
                                val a2 = (1f - p2) * 0.28f
                                drawCircle(
                                    color = animatedAccent.copy(alpha = a2),
                                    radius = r2,
                                    center = center,
                                    style = Stroke(width = 1.8.dp.toPx())
                                )
                                drawCircle(
                                    color = animatedAccent.copy(alpha = 0.20f),
                                    radius = size.minDimension * 0.39f,
                                    center = center,
                                    style = Stroke(
                                        width = 1.4.dp.toPx(),
                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), orbitAngle * 1.5f)
                                    )
                                )
                            }

                            Surface(
                                shape = RoundedCornerShape(30.dp),
                                color = animatedContainer,
                                tonalElevation = 6.dp,
                                shadowElevation = 8.dp,
                                border = BorderStroke(1.5.dp, animatedAccent.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .size(96.dp)
                                    .offset(y = floatBob.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.linearGradient(
                                                listOf(
                                                    animatedContainer,
                                                    animatedAccent.copy(alpha = 0.16f)
                                                )
                                            )
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = slide.primaryIcon,
                                        contentDescription = null,
                                        tint = animatedAccent,
                                        modifier = Modifier.size(46.dp)
                                    )
                                }
                            }

                            Surface(
                                shape = CircleShape,
                                color = colorScheme.surfaceContainerLowest,
                                shadowElevation = 4.dp,
                                border = BorderStroke(1.dp, animatedAccent.copy(alpha = 0.28f)),
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 14.dp, end = 12.dp)
                                    .offset(y = (-floatBob * 0.65f).dp)
                                    .size(42.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = slide.secondaryIconTop,
                                        contentDescription = null,
                                        tint = animatedAccent,
                                        modifier = Modifier
                                            .size(20.dp)
                                            .rotate(sin(Math.toRadians(orbitAngle.toDouble() * 2.0)).toFloat() * 8f)
                                    )
                                }
                            }

                            Surface(
                                shape = CircleShape,
                                color = colorScheme.surfaceContainerLowest,
                                shadowElevation = 4.dp,
                                border = BorderStroke(1.dp, animatedAccent.copy(alpha = 0.28f)),
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(bottom = 14.dp, start = 12.dp)
                                    .offset(y = (floatBob * 0.6f).dp)
                                    .size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = slide.secondaryIconBottom,
                                        contentDescription = null,
                                        tint = animatedAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        Surface(
                            shape = RoundedCornerShape(50),
                            color = animatedAccent.copy(alpha = 0.13f)
                        ) {
                            Text(
                                text = slide.badgeFa,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = animatedAccent,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = slide.titleFa,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Center,
                            color = colorScheme.onBackground,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = slide.subtitleFa,
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center,
                            color = colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )

                        if (slide.highlights.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(18.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                slide.highlights.forEach { chip ->
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = colorScheme.surfaceContainerLowest,
                                        border = BorderStroke(0.7.dp, colorScheme.outlineVariant.copy(alpha = 0.7f)),
                                        tonalElevation = 1.dp
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = chip.icon,
                                                contentDescription = null,
                                                tint = animatedAccent,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Text(
                                                text = chip.label,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.padding(vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    slides.indices.forEach { idx ->
                        val isSelected = idx == currentPage
                        val pillWidth by animateDpAsState(
                            targetValue = if (isSelected) 30.dp else 9.dp,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            ),
                            label = "dot_width_$idx"
                        )
                        val dotColor by animateColorAsState(
                            targetValue = if (isSelected) animatedAccent else colorScheme.outlineVariant,
                            animationSpec = tween(260),
                            label = "dot_color_$idx"
                        )
                        Box(
                            modifier = Modifier
                                .height(9.dp)
                                .width(pillWidth)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                    }
                }

                val isLastPage = currentPage >= slides.lastIndex
                if (isLastPage) {
                    Button(
                        onClick = onFinishIntro,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = animatedAccent),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 15.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("intro_start_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "شروع استفاده از سپر پیامک",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AnimatedVisibility(
                            visible = currentPage > 0,
                            enter = fadeIn() + slideInVertically { it / 2 },
                            exit = fadeOut()
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    scope.launch {
                                        pagerState.animateScrollToPage((currentPage - 1).coerceAtLeast(0))
                                    }
                                },
                                shape = RoundedCornerShape(16.dp),
                                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("intro_prev_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("قبلی", fontWeight = FontWeight.SemiBold)
                            }
                        }

                        Button(
                            onClick = {
                                scope.launch {
                                    pagerState.animateScrollToPage(currentPage + 1)
                                }
                            },
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = animatedAccent),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 15.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("intro_next_or_start_button")
                        ) {
                            Text(
                                text = "ادامه",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

    }
}
