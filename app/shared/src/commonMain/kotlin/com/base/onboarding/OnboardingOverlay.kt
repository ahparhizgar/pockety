package com.base.onboarding

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.base.ui.ComponentPreviews
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import pockety.app.shared.generated.resources.Res
import pockety.app.shared.generated.resources.onboarding_amount_body
import pockety.app.shared.generated.resources.onboarding_amount_title
import pockety.app.shared.generated.resources.onboarding_analytics_body
import pockety.app.shared.generated.resources.onboarding_analytics_title
import pockety.app.shared.generated.resources.onboarding_categories_body
import pockety.app.shared.generated.resources.onboarding_categories_title
import pockety.app.shared.generated.resources.onboarding_category_body
import pockety.app.shared.generated.resources.onboarding_category_title
import pockety.app.shared.generated.resources.onboarding_dismiss
import pockety.app.shared.generated.resources.onboarding_got_it
import pockety.app.shared.generated.resources.onboarding_manual_add_body
import pockety.app.shared.generated.resources.onboarding_manual_add_title
import pockety.app.shared.generated.resources.onboarding_pockets_body
import pockety.app.shared.generated.resources.onboarding_pockets_title
import pockety.app.shared.generated.resources.onboarding_review_body
import pockety.app.shared.generated.resources.onboarding_review_title
import pockety.app.shared.generated.resources.onboarding_save_body
import pockety.app.shared.generated.resources.onboarding_save_title
import pockety.app.shared.generated.resources.onboarding_skip
import pockety.app.shared.generated.resources.onboarding_sms_body
import pockety.app.shared.generated.resources.onboarding_sms_guide_body
import pockety.app.shared.generated.resources.onboarding_sms_guide_title
import pockety.app.shared.generated.resources.onboarding_sms_title
import pockety.app.shared.generated.resources.onboarding_value_body
import pockety.app.shared.generated.resources.onboarding_value_title

/** The onboarding manager for the current composition; provided by the root screen. */
val LocalOnboardingManager = staticCompositionLocalOf<OnboardingManager> { FakeOnboardingManager() }

/**
 * Marks this composable as the visual target of a coach mark. While it is on screen its bounds are
 * registered with the onboarding manager; the overlay only shows a coach mark whose target is
 * currently registered (visible and ready).
 */
@Composable
fun Modifier.onboardingTarget(id: OnboardingTargetId): Modifier =
    this then OnboardingTargetElement(manager = LocalOnboardingManager.current, id = id)

private class OnboardingTargetElement(
    private val manager: OnboardingManager,
    private val id: OnboardingTargetId,
) : ModifierNodeElement<OnboardingTargetNode>() {
  override fun create(): OnboardingTargetNode = OnboardingTargetNode(manager, id)

  override fun update(node: OnboardingTargetNode) {
    node.manager = manager
    node.id = id
  }

  override fun InspectorInfo.inspectableProperties() {
    name = "onboardingTarget"
    properties["id"] = id
  }

  override fun equals(other: Any?): Boolean =
      other is OnboardingTargetElement && other.manager == manager && other.id == id

  override fun hashCode(): Int = 31 * manager.hashCode() + id.hashCode()
}

private class OnboardingTargetNode(
    var manager: OnboardingManager,
    var id: OnboardingTargetId,
) : Modifier.Node(), GlobalPositionAwareModifierNode {
  override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
    manager.setTargetBounds(id, coordinates.boundsInRoot())
  }

  override fun onDetach() {
    manager.setTargetBounds(id, null)
  }
}

private const val SCRIM_ALPHA = 0.6f
private const val HOLE_PADDING_PX = 8f

/**
 * Full-screen onboarding overlay: dims everything except the current step's target (which stays
 * fully interactive — touches inside the spotlight pass through to the real UI), blocks touches
 * elsewhere, and anchors the coach mark card above or below the target depending on free space.
 * Renders nothing when there is no active coach mark or its target is not on screen.
 */
@Composable
fun OnboardingOverlay(
    manager: OnboardingManager,
    modifier: Modifier = Modifier,
) {
  val coachMark by manager.coachMark.collectAsState()
  val current = coachMark ?: return
  val target =
      when (current) {
        is CoachMark.Initial -> current.step.target
        is CoachMark.Secondary -> current.tutorial.target
      }
  val bounds = manager.targetBounds[target] ?: return
  val holeCornerRadius = with(LocalDensity.current) { 16.dp.toPx() }

  BoxWithConstraints(modifier = modifier.fillMaxSize()) {
    val density = LocalDensity.current
    val screenWidthPx = with(density) { maxWidth.toPx() }
    val screenHeightPx = with(density) { maxHeight.toPx() }
    val hole = bounds.inflate(HOLE_PADDING_PX)
    ScrimLayer(hole = hole, holeCornerRadius = holeCornerRadius)
    var cardSize by remember { mutableStateOf(IntSize.Zero) }
    val gapPx = with(density) { 12.dp.toPx() }
    val marginPx = with(density) { 16.dp.toPx() }
    val cardBelow = hole.center.y < screenHeightPx / 2f
    val cardX =
        (hole.left - marginPx).coerceIn(
            marginPx,
            (screenWidthPx - cardSize.width - marginPx).coerceAtLeast(marginPx),
        )
    val cardY =
        if (cardBelow) {
          (hole.bottom + gapPx).coerceAtMost(
              (screenHeightPx - cardSize.height - marginPx).coerceAtLeast(marginPx)
          )
        } else {
          (hole.top - gapPx - cardSize.height).coerceAtLeast(marginPx)
        }
    CoachMarkCard(
        coachMark = current,
        onSkip = { manager.onCoachMarkAction(CoachMarkAction.SKIP) },
        onDismiss = { manager.onCoachMarkAction(CoachMarkAction.DISMISS) },
        onConfirm = { manager.onCoachMarkAction(CoachMarkAction.CONFIRM) },
        modifier =
            Modifier.offset { IntOffset(cardX.roundToInt(), cardY.roundToInt()) }
                .onSizeChanged { cardSize = it },
    )
  }
}

@Composable
private fun ScrimLayer(
    hole: Rect,
    holeCornerRadius: Float,
) {
  val scrimColor = MaterialTheme.colorScheme.scrim
  val borderColor = MaterialTheme.colorScheme.primary
  Box(
      modifier =
          Modifier.fillMaxSize()
              .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
              .pointerInput(hole) {
                awaitPointerEventScope {
                  while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    event.changes.forEach { change ->
                      if (!hole.contains(change.position)) {
                        change.consume()
                      }
                    }
                  }
                }
              },
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      drawRect(color = scrimColor.copy(alpha = SCRIM_ALPHA))
      val holePath =
          Path().apply {
            addRoundRect(
                RoundRect(
                    rect = hole,
                    cornerRadius = CornerRadius(holeCornerRadius, holeCornerRadius),
                ),
            )
          }
      drawPath(path = holePath, color = Color.Transparent, blendMode = BlendMode.Clear)
      drawPath(path = holePath, color = borderColor, style = Stroke(width = 2.dp.toPx()))
    }
  }
}

/**
 * The coach mark card: a short title and description plus the actions for the current step — Skip
 * for optional (SMS) steps, a dismiss button for every non-final step, and a Got it button for the
 * final step and for secondary tutorials. There is intentionally no Next button: interactive steps
 * advance through the user's real actions.
 */
@Composable
fun CoachMarkCard(
    coachMark: CoachMark,
    onSkip: () -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
) {
  val canSkip = coachMark is CoachMark.Initial && coachMark.step.canSkipStep
  val isFinal =
      coachMark is CoachMark.Secondary ||
          (coachMark is CoachMark.Initial && coachMark.step == InitialOnboardingStep.VALUE)
  Surface(
      shape = RoundedCornerShape(16.dp),
      color = MaterialTheme.colorScheme.surfaceContainerHigh,
      shadowElevation = 6.dp,
      modifier = modifier.widthIn(max = 320.dp),
  ) {
    Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
          text = stringResource(coachMarkTitle(coachMark)),
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
          color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
          text = stringResource(coachMarkBody(coachMark)),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Row(
          modifier = Modifier.padding(top = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
      ) {
        if (canSkip) {
          TextButton(onClick = onSkip) { Text(text = stringResource(Res.string.onboarding_skip)) }
        }
        Spacer(modifier = Modifier.weight(1f))
        if (isFinal) {
          Button(onClick = onConfirm) { Text(text = stringResource(Res.string.onboarding_got_it)) }
        } else {
          IconButton(onClick = onDismiss) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(Res.string.onboarding_dismiss),
            )
          }
        }
      }
    }
  }
}

private fun coachMarkTitle(coachMark: CoachMark): StringResource =
    when (coachMark) {
      is CoachMark.Initial ->
          when (coachMark.step) {
            InitialOnboardingStep.SMS_DISCOVERY -> Res.string.onboarding_sms_title
            InitialOnboardingStep.SMS_GUIDE_TO_INBOX -> Res.string.onboarding_sms_guide_title
            InitialOnboardingStep.SMS_REVIEW -> Res.string.onboarding_review_title
            InitialOnboardingStep.MANUAL_ADD -> Res.string.onboarding_manual_add_title
            InitialOnboardingStep.ENTER_AMOUNT -> Res.string.onboarding_amount_title
            InitialOnboardingStep.CATEGORIZE -> Res.string.onboarding_category_title
            InitialOnboardingStep.SAVE -> Res.string.onboarding_save_title
            InitialOnboardingStep.VALUE -> Res.string.onboarding_value_title
          }
      is CoachMark.Secondary ->
          when (coachMark.tutorial) {
            SecondaryTutorial.POCKETS -> Res.string.onboarding_pockets_title
            SecondaryTutorial.ANALYTICS -> Res.string.onboarding_analytics_title
            SecondaryTutorial.CATEGORIES -> Res.string.onboarding_categories_title
          }
    }

private fun coachMarkBody(coachMark: CoachMark): StringResource =
    when (coachMark) {
      is CoachMark.Initial ->
          when (coachMark.step) {
            InitialOnboardingStep.SMS_DISCOVERY -> Res.string.onboarding_sms_body
            InitialOnboardingStep.SMS_GUIDE_TO_INBOX -> Res.string.onboarding_sms_guide_body
            InitialOnboardingStep.SMS_REVIEW -> Res.string.onboarding_review_body
            InitialOnboardingStep.MANUAL_ADD -> Res.string.onboarding_manual_add_body
            InitialOnboardingStep.ENTER_AMOUNT -> Res.string.onboarding_amount_body
            InitialOnboardingStep.CATEGORIZE -> Res.string.onboarding_category_body
            InitialOnboardingStep.SAVE -> Res.string.onboarding_save_body
            InitialOnboardingStep.VALUE -> Res.string.onboarding_value_body
          }
      is CoachMark.Secondary ->
          when (coachMark.tutorial) {
            SecondaryTutorial.POCKETS -> Res.string.onboarding_pockets_body
            SecondaryTutorial.ANALYTICS -> Res.string.onboarding_analytics_body
            SecondaryTutorial.CATEGORIES -> Res.string.onboarding_categories_body
          }
    }

@ComponentPreviews
@Composable
private fun CoachMarkCardPreview() {
  MaterialTheme {
    Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      CoachMarkCard(
          coachMark = CoachMark.Initial(InitialOnboardingStep.SMS_DISCOVERY),
          onSkip = {},
          onDismiss = {},
          onConfirm = {},
      )
      CoachMarkCard(
          coachMark = CoachMark.Initial(InitialOnboardingStep.VALUE),
          onSkip = {},
          onDismiss = {},
          onConfirm = {},
      )
    }
  }
}
