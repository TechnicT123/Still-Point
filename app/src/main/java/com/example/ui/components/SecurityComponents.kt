package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.local.PasscodeHasher
import com.example.data.local.StillpointSettings
import com.example.ui.theme.LocalAnimationSpeedMultiplier
import com.example.ui.theme.LocalStillpointThemeStyle
import com.example.ui.theme.StillpointButton
import com.example.ui.theme.StillpointDialog
import com.example.ui.theme.StillpointMotion
import com.example.ui.theme.StillpointOutlinedButton
import com.example.ui.theme.StillpointProgressBar
import com.example.ui.theme.StillpointSurfaceCard
import com.example.ui.theme.aeroGlossSurface
import com.example.ui.theme.friendlyPressScale
import kotlinx.coroutines.delay

const val DEFAULT_PAUSE_PHRASE = "I choose to pause my focus"
const val DEFAULT_STRICT_PAUSE_PHRASE = "I intentionally pause all still point blocks"

/**
 * Full-screen passcode unlock overlay used to unlock editing existing limits or Pause Protection.
 * Displays the exact number of dots matching [expectedPinLength] (4–8) so longer codes show all
 * dot slots clearly while unlocking.
 */
@Composable
fun PasscodeUnlockOverlay(
    title: String = "Unlock Limits",
    subtitle: String = "Enter your passcode to modify existing limits or pause protection.",
    expectedPinLength: Int = 0,
    onVerifyPasscode: (String) -> Boolean,
    onUnlocked: () -> Unit,
    onDismiss: () -> Unit
) {
    FullScreenSetupDialog(
        title = title,
        subtitle = "Passcode verification",
        onDismiss = onDismiss,
        closeButtonTestTag = "passcode_unlock_close"
    ) { innerPadding ->
        SettingsPasscodeLockGate(
            onVerifyPasscode = onVerifyPasscode,
            onUnlocked = onUnlocked,
            expectedPinLength = expectedPinLength,
            title = title,
            subtitle = subtitle,
            unlockButtonLabel = "Unlock",
            modifier = Modifier.padding(innerPadding)
        )
    }
}

/**
 * Passcode keypad view for unlocking protected controls.
 * When [expectedPinLength] is known (4–8), renders that exact number of dots and automatically
 * verifies as soon as the final digit is tapped.
 */
@Composable
fun SettingsPasscodeLockGate(
    onVerifyPasscode: (String) -> Boolean,
    onUnlocked: () -> Unit,
    modifier: Modifier = Modifier,
    expectedPinLength: Int = 0,
    title: String = "Limits Locked",
    subtitle: String = "Enter your passcode to change existing limits or pause protection.",
    unlockButtonLabel: String = "Unlock"
) {
    var enteredPin by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val knownLength = expectedPinLength.takeIf { it in PasscodeHasher.MIN_PASSCODE_LENGTH..PasscodeHasher.MAX_PASSCODE_LENGTH } ?: 0
    val maxInputLength = if (knownLength > 0) knownLength else PasscodeHasher.MAX_PASSCODE_LENGTH
    val displayedDotCount = if (knownLength > 0) {
        knownLength
    } else {
        maxOf(PasscodeHasher.MIN_PASSCODE_LENGTH, enteredPin.length)
    }

    fun submitPin(pin: String) {
        if (pin.length < PasscodeHasher.MIN_PASSCODE_LENGTH) {
            errorMessage = "Enter at least ${PasscodeHasher.MIN_PASSCODE_LENGTH} digits"
            return
        }
        if (onVerifyPasscode(pin)) {
            errorMessage = null
            enteredPin = ""
            onUnlocked()
        } else {
            errorMessage = "Incorrect passcode. Try again."
            enteredPin = ""
        }
    }

    fun appendDigit(digit: String) {
        if (enteredPin.length >= maxInputLength) return
        val next = enteredPin + digit
        enteredPin = next
        errorMessage = null
        if (knownLength > 0) {
            if (next.length == knownLength) {
                if (onVerifyPasscode(next)) {
                    enteredPin = ""
                    onUnlocked()
                } else {
                    errorMessage = "Incorrect passcode. Try again."
                    enteredPin = ""
                }
            }
        } else if (next.length >= PasscodeHasher.MIN_PASSCODE_LENGTH && onVerifyPasscode(next)) {
            enteredPin = ""
            onUnlocked()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 20.dp)
            .testTag("settings_lock_screen"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        PasscodeKeypadSurface(
            icon = Icons.Rounded.Lock,
            iconDescription = title,
            title = title,
            subtitle = subtitle,
            enteredLength = enteredPin.length,
            dotCount = displayedDotCount,
            helperLabel = if (knownLength > 0) "$knownLength-digit passcode" else null,
            errorMessage = errorMessage,
            onDigit = ::appendDigit,
            onClear = {
                enteredPin = ""
                errorMessage = null
            },
            onBackspace = {
                if (enteredPin.isNotEmpty()) {
                    enteredPin = enteredPin.dropLast(1)
                    errorMessage = null
                }
            },
            primaryButtonLabel = unlockButtonLabel,
            primaryButtonIcon = Icons.Rounded.LockOpen,
            primaryButtonEnabled = enteredPin.length >= PasscodeHasher.MIN_PASSCODE_LENGTH,
            primaryButtonTestTag = "settings_pin_unlock_button",
            onPrimaryClick = { submitPin(enteredPin) }
        )
    }
}

enum class ManagePasscodeMode {
    SET_NEW,
    CHANGE,
    REMOVE
}

private enum class PasscodeSetupStep {
    VERIFY_CURRENT,
    CREATE_NEW,
    CONFIRM_NEW
}

/**
 * Full-screen guided Passcode Setup Screen for creating, changing, or removing the
 * Limits & Pause Protection passcode.
 */
@Composable
fun PasscodeSetupScreen(
    mode: ManagePasscodeMode,
    currentPasscodeLength: Int = 0,
    onVerifyCurrent: (String) -> Boolean,
    onSavePasscode: (String) -> Unit,
    onRemovePasscode: () -> Unit,
    onDismiss: () -> Unit
) {
    val initialStep = when (mode) {
        ManagePasscodeMode.SET_NEW -> PasscodeSetupStep.CREATE_NEW
        ManagePasscodeMode.CHANGE, ManagePasscodeMode.REMOVE -> PasscodeSetupStep.VERIFY_CURRENT
    }
    var step by remember(mode) { mutableStateOf(initialStep) }
    var currentPin by remember(mode) { mutableStateOf("") }
    var newPin by remember(mode) { mutableStateOf("") }
    var confirmPin by remember(mode) { mutableStateOf("") }
    var errorMessage by remember(mode) { mutableStateOf<String?>(null) }

    val totalSteps = when (mode) {
        ManagePasscodeMode.SET_NEW -> 2
        ManagePasscodeMode.CHANGE -> 3
        ManagePasscodeMode.REMOVE -> 1
    }
    val stepIndex = when (mode) {
        ManagePasscodeMode.SET_NEW -> if (step == PasscodeSetupStep.CREATE_NEW) 1 else 2
        ManagePasscodeMode.CHANGE -> when (step) {
            PasscodeSetupStep.VERIFY_CURRENT -> 1
            PasscodeSetupStep.CREATE_NEW -> 2
            PasscodeSetupStep.CONFIRM_NEW -> 3
        }
        ManagePasscodeMode.REMOVE -> 1
    }

    val topTitle = when (mode) {
        ManagePasscodeMode.SET_NEW -> "Passcode Setup"
        ManagePasscodeMode.CHANGE -> "Change Passcode"
        ManagePasscodeMode.REMOVE -> "Remove Passcode"
    }
    val topSubtitle = if (totalSteps > 1) "Step $stepIndex of $totalSteps" else "Confirm removal"

    val knownCurrentLength = currentPasscodeLength.takeIf {
        it in PasscodeHasher.MIN_PASSCODE_LENGTH..PasscodeHasher.MAX_PASSCODE_LENGTH
    } ?: 0

    FullScreenSetupDialog(
        title = topTitle,
        subtitle = topSubtitle,
        onDismiss = onDismiss,
        closeButtonTestTag = "passcode_setup_close"
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 14.dp)
                .testTag("manage_passcode_dialog"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Animated step progress dots when setup has multiple steps
            if (totalSteps > 1) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(totalSteps) { idx ->
                        val active = idx + 1 <= stepIndex
                        val pillWidth by animateDpAsState(
                            targetValue = if (idx + 1 == stepIndex) 34.dp else 14.dp,
                            animationSpec = StillpointMotion.spatialFast(),
                            label = "setupStepPillWidth"
                        )
                        val pillColor by animateColorAsState(
                            targetValue = if (active) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                            },
                            animationSpec = StillpointMotion.tweenSpec(200),
                            label = "setupStepPillColor"
                        )
                        Box(
                            modifier = Modifier
                                .height(7.dp)
                                .width(pillWidth)
                                .clip(CircleShape)
                                .background(pillColor)
                        )
                    }
                }
            }

            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    (fadeIn(StillpointMotion.tweenSpec(220)) +
                        slideInHorizontally(StillpointMotion.spatialFast()) { it / 6 }) togetherWith
                        (fadeOut(StillpointMotion.tweenSpec(160)) +
                            slideOutHorizontally(StillpointMotion.tweenSpec(180)) { -it / 6 })
                },
                label = "passcodeSetupStepTransition"
            ) { activeStep ->
                when (activeStep) {
                    PasscodeSetupStep.VERIFY_CURRENT -> {
                        val dotCount = if (knownCurrentLength > 0) {
                            knownCurrentLength
                        } else {
                            maxOf(PasscodeHasher.MIN_PASSCODE_LENGTH, currentPin.length)
                        }
                        val maxLen = if (knownCurrentLength > 0) knownCurrentLength else PasscodeHasher.MAX_PASSCODE_LENGTH

                        fun verifyCurrentAndProceed(pin: String) {
                            if (onVerifyCurrent(pin)) {
                                errorMessage = null
                                currentPin = ""
                                if (mode == ManagePasscodeMode.REMOVE) {
                                    onRemovePasscode()
                                } else {
                                    step = PasscodeSetupStep.CREATE_NEW
                                }
                            } else {
                                errorMessage = "Current passcode is incorrect"
                                currentPin = ""
                            }
                        }

                        PasscodeKeypadSurface(
                            icon = if (mode == ManagePasscodeMode.REMOVE) Icons.Rounded.DeleteOutline else Icons.Rounded.Key,
                            iconDescription = "Verify current passcode",
                            title = "Enter Current Passcode",
                            subtitle = if (mode == ManagePasscodeMode.REMOVE) {
                                "Verify your passcode to unlock editing limits without a PIN."
                            } else {
                                "Verify your current passcode before choosing a new one."
                            },
                            enteredLength = currentPin.length,
                            dotCount = dotCount,
                            helperLabel = if (knownCurrentLength > 0) "$knownCurrentLength-digit passcode" else "4 to 8 digits",
                            errorMessage = errorMessage,
                            onDigit = { digit ->
                                if (currentPin.length < maxLen) {
                                    val next = currentPin + digit
                                    currentPin = next
                                    errorMessage = null
                                    if (knownCurrentLength > 0 && next.length == knownCurrentLength) {
                                        verifyCurrentAndProceed(next)
                                    } else if (knownCurrentLength == 0 &&
                                        next.length >= PasscodeHasher.MIN_PASSCODE_LENGTH &&
                                        onVerifyCurrent(next)
                                    ) {
                                        verifyCurrentAndProceed(next)
                                    }
                                }
                            },
                            onClear = {
                                currentPin = ""
                                errorMessage = null
                            },
                            onBackspace = {
                                if (currentPin.isNotEmpty()) {
                                    currentPin = currentPin.dropLast(1)
                                    errorMessage = null
                                }
                            },
                            primaryButtonLabel = if (mode == ManagePasscodeMode.REMOVE) "Remove Passcode" else "Continue",
                            primaryButtonIcon = if (mode == ManagePasscodeMode.REMOVE) {
                                Icons.Rounded.DeleteOutline
                            } else {
                                Icons.AutoMirrored.Rounded.ArrowForward
                            },
                            primaryButtonEnabled = currentPin.length >= PasscodeHasher.MIN_PASSCODE_LENGTH,
                            primaryButtonDestructive = mode == ManagePasscodeMode.REMOVE,
                            primaryButtonTestTag = "passcode_confirm_button",
                            onPrimaryClick = { verifyCurrentAndProceed(currentPin) }
                        )
                    }

                    PasscodeSetupStep.CREATE_NEW -> {
                        val dotCount = maxOf(PasscodeHasher.MIN_PASSCODE_LENGTH, newPin.length)
                        PasscodeKeypadSurface(
                            icon = Icons.Rounded.Lock,
                            iconDescription = "Create passcode",
                            title = if (mode == ManagePasscodeMode.CHANGE) "Create New Passcode" else "Create Your Passcode",
                            subtitle = "Locks changes to existing limits and pause protection. You can still add new limits anytime.",
                            enteredLength = newPin.length,
                            dotCount = dotCount,
                            helperLabel = if (newPin.length < PasscodeHasher.MIN_PASSCODE_LENGTH) {
                                "Choose 4 to 8 digits"
                            } else {
                                "${newPin.length} digits selected • Tap Continue or add more (up to 8)"
                            },
                            errorMessage = errorMessage,
                            onDigit = { digit ->
                                if (newPin.length < PasscodeHasher.MAX_PASSCODE_LENGTH) {
                                    newPin += digit
                                    errorMessage = null
                                }
                            },
                            onClear = {
                                newPin = ""
                                errorMessage = null
                            },
                            onBackspace = {
                                if (newPin.isNotEmpty()) {
                                    newPin = newPin.dropLast(1)
                                    errorMessage = null
                                }
                            },
                            primaryButtonLabel = "Continue",
                            primaryButtonIcon = Icons.AutoMirrored.Rounded.ArrowForward,
                            primaryButtonEnabled = PasscodeHasher.isValidFormat(newPin),
                            primaryButtonTestTag = "passcode_continue_button",
                            onPrimaryClick = {
                                if (!PasscodeHasher.isValidFormat(newPin)) {
                                    errorMessage = "Use 4 to 8 numeric digits"
                                } else {
                                    errorMessage = null
                                    confirmPin = ""
                                    step = PasscodeSetupStep.CONFIRM_NEW
                                }
                            }
                        )
                    }

                    PasscodeSetupStep.CONFIRM_NEW -> {
                        val targetLength = newPin.length.coerceIn(
                            PasscodeHasher.MIN_PASSCODE_LENGTH,
                            PasscodeHasher.MAX_PASSCODE_LENGTH
                        )

                        fun finishConfirm(pin: String) {
                            if (pin == newPin) {
                                errorMessage = null
                                onSavePasscode(newPin)
                            } else {
                                errorMessage = "Passcodes don't match. Re-enter to confirm."
                                confirmPin = ""
                            }
                        }

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            PasscodeKeypadSurface(
                                icon = Icons.Rounded.CheckCircle,
                                iconDescription = "Confirm passcode",
                                title = "Confirm Passcode",
                                subtitle = "Re-enter your $targetLength-digit passcode to finish setup.",
                                enteredLength = confirmPin.length,
                                dotCount = targetLength,
                                helperLabel = "${confirmPin.length} of $targetLength digits",
                                errorMessage = errorMessage,
                                onDigit = { digit ->
                                    if (confirmPin.length < targetLength) {
                                        val next = confirmPin + digit
                                        confirmPin = next
                                        errorMessage = null
                                        if (next.length == targetLength) {
                                            finishConfirm(next)
                                        }
                                    }
                                },
                                onClear = {
                                    confirmPin = ""
                                    errorMessage = null
                                },
                                onBackspace = {
                                    if (confirmPin.isNotEmpty()) {
                                        confirmPin = confirmPin.dropLast(1)
                                        errorMessage = null
                                    }
                                },
                                primaryButtonLabel = if (mode == ManagePasscodeMode.CHANGE) "Save New Passcode" else "Enable Passcode Lock",
                                primaryButtonIcon = Icons.Rounded.CheckCircle,
                                primaryButtonEnabled = confirmPin.length == targetLength,
                                primaryButtonTestTag = "passcode_confirm_button",
                                onPrimaryClick = { finishConfirm(confirmPin) }
                            )

                            StillpointOutlinedButton(
                                onClick = {
                                    confirmPin = ""
                                    errorMessage = null
                                    step = PasscodeSetupStep.CREATE_NEW
                                },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.testTag("passcode_setup_back_step")
                            ) {
                                Text("Change chosen digits")
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Backward-compatible entry point delegating to the full-screen [PasscodeSetupScreen].
 */
@Composable
fun ManagePasscodeDialog(
    mode: ManagePasscodeMode,
    onVerifyCurrent: (String) -> Boolean,
    onSavePasscode: (String) -> Unit,
    onRemovePasscode: () -> Unit,
    onDismiss: () -> Unit,
    currentPasscodeLength: Int = 0
) {
    PasscodeSetupScreen(
        mode = mode,
        currentPasscodeLength = currentPasscodeLength,
        onVerifyCurrent = onVerifyCurrent,
        onSavePasscode = onSavePasscode,
        onRemovePasscode = onRemovePasscode,
        onDismiss = onDismiss
    )
}

@Composable
private fun PasscodeKeypadSurface(
    icon: ImageVector,
    iconDescription: String,
    title: String,
    subtitle: String,
    enteredLength: Int,
    dotCount: Int,
    helperLabel: String?,
    errorMessage: String?,
    onDigit: (String) -> Unit,
    onClear: () -> Unit,
    onBackspace: () -> Unit,
    primaryButtonLabel: String,
    primaryButtonIcon: ImageVector,
    primaryButtonEnabled: Boolean,
    primaryButtonTestTag: String,
    onPrimaryClick: () -> Unit,
    primaryButtonDestructive: Boolean = false
) {
    val themeStyle = LocalStillpointThemeStyle.current
    val speedMultiplier = LocalAnimationSpeedMultiplier.current

    StillpointSurfaceCard(
        shape = RoundedCornerShape(30.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 420.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(CircleShape)
                    .then(
                        if (themeStyle.isSkeuomorphicAero) {
                            Modifier.aeroGlossSurface(
                                shape = CircleShape,
                                containerColor = if (primaryButtonDestructive) {
                                    MaterialTheme.colorScheme.errorContainer
                                } else {
                                    MaterialTheme.colorScheme.primaryContainer
                                },
                                isTonalOrOutlined = true,
                                isDark = themeStyle.isDark,
                                enabled = true
                            )
                        } else {
                            Modifier.background(
                                if (primaryButtonDestructive) {
                                    MaterialTheme.colorScheme.errorContainer
                                } else {
                                    MaterialTheme.colorScheme.primaryContainer
                                }
                            )
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = iconDescription,
                    tint = if (primaryButtonDestructive) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier.size(28.dp)
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }

            // Animated PIN Dot Indicator Row — displays exact dotCount (4..8)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(if (dotCount >= 7) 9.dp else 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .padding(vertical = 4.dp)
                        .testTag("pin_dots_row")
                ) {
                    repeat(dotCount) { index ->
                        val filled = index < enteredLength
                        val dotScale by animateFloatAsState(
                            targetValue = if (filled) 1.16f else 1.0f,
                            animationSpec = StillpointMotion.spatialExpressive(speedMultiplier),
                            label = "pinDotScale_$index"
                        )
                        val dotFill by animateColorAsState(
                            targetValue = if (filled) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            },
                            animationSpec = StillpointMotion.tweenSpec(160, speedMultiplier),
                            label = "pinDotColor_$index"
                        )
                        Box(
                            modifier = Modifier
                                .size(if (dotCount >= 7) 12.dp else 14.dp)
                                .graphicsLayer {
                                    scaleX = dotScale
                                    scaleY = dotScale
                                }
                                .clip(CircleShape)
                                .background(dotFill)
                                .border(
                                    width = 1.5.dp,
                                    color = if (filled) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    },
                                    shape = CircleShape
                                )
                                .testTag("pin_dot_$index")
                        )
                    }
                }
                if (helperLabel != null) {
                    Text(
                        text = helperLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }

            AnimatedVisibility(visible = errorMessage != null) {
                Text(
                    text = errorMessage.orEmpty(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("settings_pin_error")
                )
            }

            // Numeric Keypad Grid
            val keypadRows = listOf(
                listOf("1", "2", "3"),
                listOf("4", "5", "6"),
                listOf("7", "8", "9")
            )
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                keypadRows.forEach { rowDigits ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        rowDigits.forEach { digit ->
                            PinKeypadOrb(
                                label = digit,
                                onClick = { onDigit(digit) },
                                modifier = Modifier.testTag("settings_pin_digit_$digit")
                            )
                        }
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PinKeypadOrb(
                        label = "C",
                        isSecondary = true,
                        onClick = onClear,
                        modifier = Modifier.testTag("settings_pin_clear")
                    )
                    PinKeypadOrb(
                        label = "0",
                        onClick = { onDigit("0") },
                        modifier = Modifier.testTag("settings_pin_digit_0")
                    )
                    PinKeypadActionOrb(
                        contentDescription = "Backspace",
                        onClick = onBackspace,
                        modifier = Modifier.testTag("settings_pin_backspace")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Backspace,
                            contentDescription = "Backspace",
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            StillpointButton(
                onClick = onPrimaryClick,
                enabled = primaryButtonEnabled,
                colors = if (primaryButtonDestructive) {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                } else {
                    ButtonDefaults.buttonColors()
                },
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag(primaryButtonTestTag)
            ) {
                Icon(primaryButtonIcon, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(primaryButtonLabel)
            }
        }
    }
}

@Composable
private fun PinKeypadOrb(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isSecondary: Boolean = false
) {
    val style = LocalStillpointThemeStyle.current
    val interactionSource = remember { MutableInteractionSource() }
    val baseColor = if (isSecondary) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        MaterialTheme.colorScheme.surfaceContainerLowest
    }
    val textColor = if (isSecondary) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Box(
        modifier = modifier
            .size(64.dp)
            .friendlyPressScale(interactionSource, pressedScale = 0.92f)
            .clip(CircleShape)
            .then(
                if (style.isSkeuomorphicAero) {
                    Modifier.aeroGlossSurface(
                        shape = CircleShape,
                        containerColor = baseColor,
                        isTonalOrOutlined = true,
                        isDark = style.isDark,
                        enabled = true
                    )
                } else {
                    Modifier
                        .background(baseColor)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f), CircleShape)
                }
            )
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = textColor
        )
    }
}

@Composable
private fun PinKeypadActionOrb(
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit
) {
    val style = LocalStillpointThemeStyle.current
    val interactionSource = remember { MutableInteractionSource() }
    val baseColor = MaterialTheme.colorScheme.surfaceContainerHigh
    Box(
        modifier = modifier
            .size(64.dp)
            .friendlyPressScale(interactionSource, pressedScale = 0.92f)
            .clip(CircleShape)
            .then(
                if (style.isSkeuomorphicAero) {
                    Modifier.aeroGlossSurface(
                        shape = CircleShape,
                        containerColor = baseColor,
                        isTonalOrOutlined = true,
                        isDark = style.isDark,
                        enabled = true
                    )
                } else {
                    Modifier
                        .background(baseColor)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f), CircleShape)
                }
            )
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                role = Role.Button,
                onClickLabel = contentDescription,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        icon()
    }
}

/**
 * Deliberate friction gate shown before allowing the user to pause all Still Point blocks.
 * Supports custom wait duration ([customWaitSeconds]) and custom confirmation phrase ([customPhrase]).
 */
@Composable
fun PauseBlocksFrictionDialog(
    difficulty: String = StillpointSettings.PAUSE_DIFFICULTY_EASY,
    isPasscodeRequired: Boolean,
    onVerifyPasscode: (String) -> Boolean,
    onPassed: () -> Unit,
    onDismiss: () -> Unit,
    overrideWaitSeconds: Int? = null,
    customWaitSeconds: Int = StillpointSettings.DEFAULT_PAUSE_WAIT_SECONDS,
    customPhrase: String = "",
    requireWait: Boolean? = null,
    requirePhrase: Boolean? = null,
    requirePasscode: Boolean? = null,
    subjectLabel: String? = null
) {
    val safeWait = customWaitSeconds.coerceIn(
        StillpointSettings.MIN_PAUSE_WAIT_SECONDS,
        StillpointSettings.MAX_PAUSE_WAIT_SECONDS
    )
    val effectiveWaitEnabled = requireWait ?: (difficulty in setOf(
        StillpointSettings.PAUSE_DIFFICULTY_WAIT,
        StillpointSettings.PAUSE_DIFFICULTY_PHRASE,
        StillpointSettings.PAUSE_DIFFICULTY_STRICT
    ))
    val effectivePhraseEnabled = requirePhrase ?: (difficulty in setOf(
        StillpointSettings.PAUSE_DIFFICULTY_PHRASE,
        StillpointSettings.PAUSE_DIFFICULTY_STRICT
    ))
    val effectivePinEnabled = (requirePasscode ?: (difficulty == StillpointSettings.PAUSE_DIFFICULTY_STRICT)) &&
        isPasscodeRequired

    val requiredWaitSeconds = overrideWaitSeconds ?: if (effectiveWaitEnabled) safeWait else 0
    val trimmedCustom = customPhrase.trim()
    val requiredPhrase = if (effectivePhraseEnabled) {
        trimmedCustom.ifEmpty {
            if (effectivePinEnabled) DEFAULT_STRICT_PAUSE_PHRASE else DEFAULT_PAUSE_PHRASE
        }
    } else {
        null
    }
    val requirePin = effectivePinEnabled

    var remainingSeconds by remember(effectiveWaitEnabled, requiredWaitSeconds) {
        mutableIntStateOf(requiredWaitSeconds)
    }
    var phraseInput by remember { mutableStateOf("") }
    var pinInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }
    var isForegroundActive by remember { mutableStateOf(true) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isForegroundActive = true
                Lifecycle.Event.ON_PAUSE -> isForegroundActive = false
                Lifecycle.Event.ON_STOP -> {
                    isForegroundActive = false
                    onDismiss()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(requiredWaitSeconds, isForegroundActive) {
        while (isForegroundActive && remainingSeconds > 0) {
            delay(1000L)
            if (isForegroundActive) {
                remainingSeconds = (remainingSeconds - 1).coerceAtLeast(0)
            }
        }
    }

    val waitComplete = remainingSeconds <= 0
    val phraseMatches = requiredPhrase == null ||
        phraseInput.trim().equals(requiredPhrase, ignoreCase = true)
    val canProceed = waitComplete && phraseMatches && (!requirePin || pinInput.length >= PasscodeHasher.MIN_PASSCODE_LENGTH)

    val waitProgress = if (requiredWaitSeconds > 0) {
        1f - (remainingSeconds.toFloat() / requiredWaitSeconds.toFloat())
    } else {
        1f
    }

    val dialogTitle = when {
        requirePin && requiredPhrase != null -> "Strict Pause Verification"
        requirePin -> "Passcode Required to Pause"
        requiredPhrase != null -> "Confirm Intentional Pause"
        else -> "Pause Reflection Check"
    }

    StillpointDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Shield,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary
            )
        },
        title = { Text(text = dialogTitle) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .testTag("pause_friction_dialog"),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (subjectLabel.isNullOrBlank()) {
                        "Pause protection is active to prevent impulsive bypassing of your limits."
                    } else {
                        "Pause protection is active before pausing blocks for $subjectLabel."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (requiredWaitSeconds > 0) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Timer,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (remainingSeconds > 0) {
                                        "Wait ${remainingSeconds}s before pausing"
                                    } else {
                                        "Reflection wait complete"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            StillpointProgressBar(
                                progress = waitProgress,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                            )
                        }
                    }
                }

                if (requiredPhrase != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Type the phrase below to confirm:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = requiredPhrase,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                        OutlinedTextField(
                            value = phraseInput,
                            onValueChange = { phraseInput = it },
                            placeholder = { Text("Enter exact phrase...") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pause_friction_phrase_input")
                        )
                    }
                }

                if (requirePin) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedTextField(
                            value = pinInput,
                            onValueChange = { raw ->
                                pinInput = raw.filter { it.isDigit() }.take(PasscodeHasher.MAX_PASSCODE_LENGTH)
                                pinError = null
                            },
                            label = { Text("Limits Passcode") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pause_friction_pin_input")
                        )
                        if (pinError != null) {
                            Text(
                                text = pinError.orEmpty(),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            StillpointButton(
                onClick = {
                    if (requirePin && !onVerifyPasscode(pinInput)) {
                        pinError = "Incorrect passcode"
                        return@StillpointButton
                    }
                    onPassed()
                },
                enabled = canProceed,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                modifier = Modifier.testTag("pause_friction_confirm_button")
            ) {
                Text(if (remainingSeconds > 0) "Wait ${remainingSeconds}s" else "Continue to Pause")
            }
        },
        dismissButton = {
            StillpointOutlinedButton(onClick = onDismiss) {
                Text("Stay Focused")
            }
        }
    )
}
