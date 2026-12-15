package com.sblashkov.yesnorandomizer.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.opengl.Matrix
import android.os.Build
import android.text.TextPaint
import android.text.TextUtils
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.createBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.sblashkov.yesnorandomizer.R
import com.sblashkov.yesnorandomizer.mode.DieMechanics
import com.sblashkov.yesnorandomizer.mode.DieOption
import com.sblashkov.yesnorandomizer.mode.DiePreset
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import java.util.Locale
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.sqrt

@Composable
fun AnswerDice(
  state: AnswerDiceState,
  modifier: Modifier = Modifier,
  soundEnabled: Boolean = true,
  hapticsEnabled: Boolean = true
) {
  val context = LocalContext.current
  val isInPreview = LocalInspectionMode.current
  val configuration = LocalConfiguration.current
  val colorScheme = MaterialTheme.colorScheme
  val preset = state.activePreset
  val labels = remember(context, configuration.locales, colorScheme, preset) {
    DiceLabels.forPreset(context, preset, colorScheme)
  }
  val soundPlayer = remember(context, isInPreview) {
    if (isInPreview) null else DiceSoundPlayer(context)
  }
  DisposableEffect(soundPlayer) {
    onDispose { soundPlayer?.close() }
  }
  val currentSoundEnabled by rememberUpdatedState(soundEnabled)
  val currentHapticsEnabled by rememberUpdatedState(hapticsEnabled)
  val diceColors = remember(colorScheme) { DiceColors.fromScheme(colorScheme) }

  val diceView = remember(context) {
    // Seed the renderer before it can draw its first frame, including when the
    // AndroidView is recreated on return from picture-in-picture.
    DiceTextureView(
      context, diceColors, state.rotationXDegrees, state.rotationYDegrees,
      state.orientation.matrix(), labels
    )
  }

  DisposableEffect(diceView) {
    onDispose { diceView.close() }
  }

  val lifecycle = LocalLifecycleOwner.current.lifecycle
  DisposableEffect(diceView, lifecycle, state) {
    // Release the EGL context (including textures) while the UI is hidden.
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_START -> diceView.onResume()
        Lifecycle.Event.ON_STOP -> {
          diceView.updateOrientation(state.orientation)
          diceView.onPause()
        }

        else -> Unit
      }
    }
    if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
      diceView.onPause()
    }
    lifecycle.addObserver(observer)
    onDispose {
      lifecycle.removeObserver(observer)
      diceView.onPause()
    }
  }

  // Refresh only the atlas pixels; retain the live GL view, mesh and motion.
  LaunchedEffect(diceView, diceColors, labels) {
    diceView.updateAppearance(diceColors, labels)
  }

  LaunchedEffect(diceView, state.orientation) {
    diceView.updateOrientation(state.orientation)
  }

  var deliveredFeedback by remember(state) { mutableIntStateOf(state.landingFeedback) }
  LaunchedEffect(state.landingFeedback) {
    if (deliveredFeedback != state.landingFeedback) {
      deliveredFeedback = state.landingFeedback
      if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
        // Deliver crisp haptic + single landing sound only when the cube settles.
        if (currentHapticsEnabled) {
          val haptic = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
          } else {
            HapticFeedbackConstants.CONTEXT_CLICK
          }
          diceView.performHapticFeedback(haptic)
        }
        if (currentSoundEnabled) {
          soundPlayer?.playLanding()
        }
      }
    }
  }

  val answer = state.activeAnswerLabel ?: stringResource(state.answer)
  val resultLabel = stringResource(R.string.dice_result_accessibility)
  Box(
    modifier = modifier
      .size(300.dp)
      .diceGestures(state)
      .semantics {
        contentDescription = resultLabel
        stateDescription = answer
        liveRegion = LiveRegionMode.Polite
      },
    contentAlignment = Alignment.Center
  ) {
    AndroidView(
      factory = { diceView },
      modifier = Modifier.fillMaxSize()
    )
    // Subtle studio contact shadow grounding the ceramic cube to match AnswerWheel.
    val isDark = colorScheme.background.luminance() < 0.5f
    Canvas(
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .fillMaxWidth(0.56f)
        .height(18.dp)
        .padding(bottom = 2.dp)
    ) {
      drawOval(
        brush = Brush.radialGradient(
          colors = listOf(
            androidx.compose.ui.graphics.Color(0xFF141210).copy(alpha = if (isDark) 0.30f else 0.11f),
            androidx.compose.ui.graphics.Color.Transparent
          ),
          center = Offset(size.width / 2f, size.height / 2f),
          radius = (size.width / 2f).coerceAtLeast(1f)
        )
      )
    }
  }
}

/**
 * Compact interactive 3D preview cube for the Die Editor: rotatable 360° by dragging with no
 * sound, haptics, or decision-store side effects.
 */
@Composable
internal fun DiePreviewCube(
  labels: DiceLabels,
  backgroundColor: androidx.compose.ui.graphics.Color,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val colorScheme = MaterialTheme.colorScheme
  val diceColors = remember(colorScheme, backgroundColor) {
    DiceColors.fromScheme(colorScheme).copy(background = backgroundColor.toArgb())
  }
  var orientation by remember {
    mutableStateOf(DiceFace.FRONT.orientation.dragged(-24f, 36f))
  }
  val diceView = remember(context) {
    DiceTextureView(
      context, diceColors, 0f, 0f, orientation.matrix(), labels
    )
  }
  DisposableEffect(diceView) {
    onDispose { diceView.close() }
  }
  val lifecycle = LocalLifecycleOwner.current.lifecycle
  DisposableEffect(diceView, lifecycle) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_START -> diceView.onResume()
        Lifecycle.Event.ON_STOP -> diceView.onPause()
        else -> Unit
      }
    }
    if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
      diceView.onPause()
    }
    lifecycle.addObserver(observer)
    onDispose {
      lifecycle.removeObserver(observer)
      diceView.onPause()
    }
  }
  LaunchedEffect(diceView, diceColors, labels) {
    diceView.updateAppearance(diceColors, labels)
  }
  LaunchedEffect(diceView, orientation) {
    diceView.updateOrientation(orientation)
  }

  val previewDescription = stringResource(R.string.die_preview_cube_accessibility)
  Box(
    modifier = modifier
      .pointerInput(Unit) {
        detectDragGestures { change, dragAmount ->
          change.consume()
          orientation = orientation.dragged(dragAmount.x * 0.65f, dragAmount.y * 0.65f)
        }
      }
      .semantics { contentDescription = previewDescription },
    contentAlignment = Alignment.Center
  ) {
    AndroidView(
      factory = { diceView },
      modifier = Modifier.fillMaxSize()
    )
  }
}

data class DiceColors(
  val background: Int,
  val yesColor: Int,
  val onYesColor: Int,
  val noColor: Int,
  val onNoColor: Int,
  val bodyColor: Int = Color.GRAY
) {
  companion object {
    internal fun fromScheme(scheme: ColorScheme) = DiceColors(
      background = scheme.background.toArgb(),
      yesColor = scheme.primary.toArgb(),
      onYesColor = scheme.onPrimary.toArgb(),
      noColor = scheme.tertiary.toArgb(),
      onNoColor = scheme.onTertiary.toArgb(),
      // Lift the neutral body above a dark background without a bright rim.
      bodyColor = (if (scheme.background.luminance() < 0.5f)
        scheme.surfaceContainerHighest else scheme.surfaceContainerLow).toArgb()
    )
  }
}

data class DiceFaceSpec(
  val label: String,
  val backgroundColor: Int,
  val textColor: Int,
  val pipCount: Int? = null
)

data class DiceLabels(
  val yes: String,
  val no: String,
  val customFaces: List<DiceFaceSpec> = emptyList()
) {
  companion object {
    internal fun forPreset(context: Context, preset: DiePreset?, scheme: ColorScheme): DiceLabels =
      if (preset == null || preset.isDefaultEqualYesNo) from(context)
      else fromPreset(context, preset, scheme)

    internal fun from(context: Context): DiceLabels {
      val locale = context.resources.configuration.locales[0] ?: Locale.ROOT
      return DiceLabels(
        context.getString(R.string.yes_value).uppercase(locale),
        context.getString(R.string.no_value).uppercase(locale)
      )
    }

    internal fun fromPreset(
      context: Context,
      preset: DiePreset,
      colorScheme: ColorScheme
    ): DiceLabels {
      val locale = context.resources.configuration.locales[0] ?: Locale.ROOT
      val specs = DieMechanics.allocateSixFaces(preset).map { option ->
        val (bgColor, textColor) = option.paletteSlot.faceColors(colorScheme)
        DiceFaceSpec(
          label = option.cubeDisplayLabel(locale),
          backgroundColor = bgColor.toArgb(),
          textColor = textColor.toArgb(),
          pipCount = option.pipCount
        )
      }
      return DiceLabels(
        yes = context.getString(R.string.yes_value).uppercase(locale),
        no = context.getString(R.string.no_value).uppercase(locale),
        customFaces = specs
      )
    }

    internal fun forEditorPreview(
      options: List<DieOption>,
      colorScheme: ColorScheme,
      locale: Locale
    ): DiceLabels {
      val openBg = colorScheme.surfaceContainerHighest.toArgb()
      val openFg = colorScheme.onSurfaceVariant.toArgb()
      val specs = DieMechanics.previewSixFaces(options).map { option ->
        if (option == null) {
          DiceFaceSpec(label = "?", backgroundColor = openBg, textColor = openFg)
        } else {
          val (bgColor, textColor) = option.paletteSlot.faceColors(colorScheme)
          DiceFaceSpec(
            label = option.cubeDisplayLabel(locale).ifBlank { "?" },
            backgroundColor = bgColor.toArgb(),
            textColor = textColor.toArgb(),
            pipCount = option.pipCount
          )
        }
      }
      return DiceLabels(yes = "", no = "", customFaces = specs)
    }
  }
}

class DiceRenderer(
  private val context: Context,
  private var diceColors: DiceColors,
  private var rotationX: Float = 0f,
  private var rotationY: Float = 0f,
  initialOrientation: FloatArray? = null,
  private var labels: DiceLabels = DiceLabels.from(context)
) : GLSurfaceView.Renderer {

  private lateinit var cube: Cube

  private val vPMatrix = FloatArray(16)
  private val projectionMatrix = FloatArray(16)
  private val viewMatrix = FloatArray(16)
  private val rotationMatrix = FloatArray(16)
  private val scratchMatrix = FloatArray(16)
  private var orientationMatrix = initialOrientation?.copyOf()

  fun updateRotation(x: Float, y: Float) {
    rotationX = x
    rotationY = y
    orientationMatrix = null
  }

  internal fun updateOrientation(matrix: FloatArray) {
    orientationMatrix = matrix
  }

  fun setDiceColors(colors: DiceColors) {
    diceColors = colors
    // Queued events can run while paused, without a current EGL context.
    // Apply texture changes in onDrawFrame, when that context is available.
  }

  internal fun setAppearance(colors: DiceColors, labels: DiceLabels) {
    diceColors = colors
    this.labels = labels
  }

  override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
    updateClearColor()
    GLES20.glEnable(GLES20.GL_DEPTH_TEST)
    GLES20.glDepthFunc(GLES20.GL_LEQUAL)
    GLES20.glEnable(GLES20.GL_CULL_FACE)
    GLES20.glCullFace(GLES20.GL_BACK)
    GLES20.glEnable(GLES20.GL_BLEND)
    GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
    cube = Cube(context, diceColors, labels)
  }

  private fun updateClearColor() {
    val r = Color.red(diceColors.background) / 255f
    val g = Color.green(diceColors.background) / 255f
    val b = Color.blue(diceColors.background) / 255f
    val a = Color.alpha(diceColors.background) / 255f
    GLES20.glClearColor(r, g, b, a)
  }

  override fun onDrawFrame(gl: GL10?) {
    updateClearColor()
    cube.updateAppearance(diceColors, labels)
    GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

    Matrix.setLookAtM(viewMatrix, 0, 0f, 0f, -4.5f, 0f, 0f, 0f, 0f, 1.0f, 0.0f)
    Matrix.multiplyMM(vPMatrix, 0, projectionMatrix, 0, viewMatrix, 0)

    Matrix.setIdentityM(rotationMatrix, 0)
    // Keep the result face readable while showing the rounded body from above.
    Matrix.rotateM(rotationMatrix, 0, 15f, 1f, 0f, 0f)
    Matrix.rotateM(rotationMatrix, 0, -15f, 0f, 1f, 0f)
    val orientation = orientationMatrix
    if (orientation == null) {
      Matrix.rotateM(rotationMatrix, 0, rotationX, 1f, 0f, 0f)
      Matrix.rotateM(rotationMatrix, 0, rotationY, 0f, 1f, 0f)
    } else {
      Matrix.multiplyMM(scratchMatrix, 0, rotationMatrix, 0, orientation, 0)
      scratchMatrix.copyInto(rotationMatrix)
    }

    Matrix.multiplyMM(scratchMatrix, 0, vPMatrix, 0, rotationMatrix, 0)

    cube.draw(scratchMatrix, rotationMatrix)
  }

  override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
    GLES20.glViewport(0, 0, width, height)
    val ratio: Float = width.toFloat() / height.toFloat()
    Matrix.frustumM(projectionMatrix, 0, -ratio, ratio, -1f, 1f, 2f, 12f)
  }
}

class Cube(
  context: Context, private var diceColors: DiceColors,
  private var labels: DiceLabels = DiceLabels.from(context)
) {
  private val vertexShaderCode =
    "uniform mat4 uVPMatrix;" +
        "uniform mat4 uRotationMatrix;" +
        "attribute vec4 vPosition;" +
        "attribute vec3 vNormal;" +
        "attribute vec2 vTexCoord;" +
        "varying vec2 _vTexCoord;" +
        "varying float _vLight;" +
        "void main() {" +
        "  gl_Position = uVPMatrix * vPosition;" +
        "  _vTexCoord = vTexCoord;" +
        "  vec3 transformedNormal = normalize(vec3(uRotationMatrix * vec4(vNormal, 0.0)));" +
        // Match the camera's -Z direction so every landed face has full theme
        // brightness (including its text), with subtle shading only when tilted.
        "  vec3 lightDir = vec3(0.0, 0.0, -1.0);" +
        "  _vLight = max(dot(transformedNormal, lightDir), 0.0) * 0.2 + 0.8;" +
        "}"

  private val fragmentShaderCode =
    "precision mediump float;" +
        "uniform sampler2D uTexture;" +
        "varying vec2 _vTexCoord;" +
        "varying float _vLight;" +
        "void main() {" +
        "  vec4 color = texture2D(uTexture, _vTexCoord);" +
        "  gl_FragColor = vec4(color.rgb * _vLight, color.a);" +
        "}"

  private var program: Int = 0
  private var textureId: Int = 0

  private val vertexBuffer: FloatBuffer
  private val normalBuffer: FloatBuffer
  private val texCoordBuffer: FloatBuffer
  private val indexBuffer: ShortBuffer

  private val vertices = floatArrayOf(
    // Front
    -1.0f, 1.0f, 1.0f, 1.0f, 1.0f, 1.0f, 1.0f, -1.0f, 1.0f, -1.0f, -1.0f, 1.0f,
    // Back
    1.0f, 1.0f, -1.0f, -1.0f, 1.0f, -1.0f, -1.0f, -1.0f, -1.0f, 1.0f, -1.0f, -1.0f,
    // Top
    -1.0f, 1.0f, -1.0f, 1.0f, 1.0f, -1.0f, 1.0f, 1.0f, 1.0f, -1.0f, 1.0f, 1.0f,
    // Bottom
    -1.0f, -1.0f, 1.0f, 1.0f, -1.0f, 1.0f, 1.0f, -1.0f, -1.0f, -1.0f, -1.0f, -1.0f,
    // Left
    -1.0f, 1.0f, -1.0f, -1.0f, 1.0f, 1.0f, -1.0f, -1.0f, 1.0f, -1.0f, -1.0f, -1.0f,
    // Right
    1.0f, 1.0f, 1.0f, 1.0f, 1.0f, -1.0f, 1.0f, -1.0f, -1.0f, 1.0f, -1.0f, 1.0f
  )

  private val texCoords = floatArrayOf(
    // Use exact atlas boundaries to avoid sampling a neighboring face at edges.
    // Front (1-Yes)
    0f, 0f, 1f / 3f, 0f, 1f / 3f, 0.5f, 0f, 0.5f,
    // Back (2-No), rotated 180 degrees
    1f / 3f, 0f, 2f / 3f, 0f, 2f / 3f, 0.5f, 1f / 3f, 0.5f,
    // Top (3-Yes), rotated 180 degrees
    1f, 0.5f, 2f / 3f, 0.5f, 2f / 3f, 0f, 1f, 0f,
    // Bottom (4-No), rotated counterclockwise
    1f / 3f, 1f, 0f, 1f, 0f, 0.5f, 1f / 3f, 0.5f,
    // Left (5-Yes), rotated clockwise
    1f / 3f, 0.5f, 2f / 3f, 0.5f, 2f / 3f, 1f, 1f / 3f, 1f,
    // Right (6-No), rotated counterclockwise
    2f / 3f, 0.5f, 1f, 0.5f, 1f, 1f, 2f / 3f, 1f,
  )

  init {
    (val vertices, val normals, val texCoords, val indices) = createRoundedCubeMesh(
      vertices,
      texCoords
    )
    vertexBuffer = ByteBuffer.allocateDirect(vertices.size * 4).run {
      order(ByteOrder.nativeOrder())
      asFloatBuffer().apply {
        put(vertices)
        position(0)
      }
    }

    normalBuffer = ByteBuffer.allocateDirect(normals.size * 4).run {
      order(ByteOrder.nativeOrder())
      asFloatBuffer().apply {
        put(normals)
        position(0)
      }
    }

    texCoordBuffer = ByteBuffer.allocateDirect(texCoords.size * 4).run {
      order(ByteOrder.nativeOrder())
      asFloatBuffer().apply {
        put(texCoords)
        position(0)
      }
    }

    indexBuffer = ByteBuffer.allocateDirect(indices.size * 2).run {
      order(ByteOrder.nativeOrder())
      asShortBuffer().apply {
        put(indices)
        position(0)
      }
    }

    val vertexShader = loadShader(GLES20.GL_VERTEX_SHADER, vertexShaderCode)
    val fragmentShader = loadShader(GLES20.GL_FRAGMENT_SHADER, fragmentShaderCode)

    program = GLES20.glCreateProgram().also {
      GLES20.glAttachShader(it, vertexShader)
      GLES20.glAttachShader(it, fragmentShader)
      GLES20.glLinkProgram(it)
    }
    GLES20.glDetachShader(program, vertexShader)
    GLES20.glDetachShader(program, fragmentShader)
    GLES20.glDeleteShader(vertexShader)
    GLES20.glDeleteShader(fragmentShader)

    textureId = generateTexture()
  }

  fun updateAppearance(colors: DiceColors, labels: DiceLabels) {
    if (diceColors == colors && this.labels == labels) return
    diceColors = colors
    this.labels = labels
    // Reuse the texture allocation, shader and geometry when text/colors change.
    textureId = generateTexture()
  }

  private fun generateTexture(): Int {
    val size = 512
    val bitmap = createBitmap(size, size)
    val canvas = Canvas(bitmap)
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
      textAlign = Paint.Align.CENTER
      isFakeBoldText = true
      typeface = Typeface.SANS_SERIF
    }

    val yesColor = diceColors.yesColor
    val onYesColor = diceColors.onYesColor
    val noColor = diceColors.noColor
    val onNoColor = diceColors.onNoColor

    val cellW = size / 3f
    val cellH = size / 2f
    val cornerRadius = 30f
    val horizontalPadding = 20f
    val faceInsetX = cellW * DICE_BEVEL_RADIUS / 2f + 1f
    val faceInsetY = cellH * DICE_BEVEL_RADIUS / 2f + 1f

    // Each atlas cell fills its whole face, so the rounded edges stay solid
    // instead of revealing the view background through the old face margins.
    canvas.drawColor(Color.TRANSPARENT, android.graphics.PorterDuff.Mode.CLEAR)

    val hasCustomFaces = labels.customFaces.size == DiceFace.entries.size
    DiceFace.entries.forEachIndexed { index, face ->
      val customSpec = if (hasCustomFaces) labels.customFaces[index] else null
      val isYes = face.answer == R.string.yes_value
      val text = customSpec?.label ?: if (isYes) labels.yes else labels.no
      val color = customSpec?.backgroundColor ?: if (isYes) yesColor else noColor
      val textColor = customSpec?.textColor ?: if (isYes) onYesColor else onNoColor
      val col = index % 3
      val row = index / 3
      val left = col * cellW
      val top = row * cellH

      paint.color = diceColors.bodyColor
      paint.style = Paint.Style.FILL
      canvas.drawRect(left, top, left + cellW, top + cellH, paint)

      val rect = RectF(
        left + faceInsetX,
        top + faceInsetY,
        left + cellW - faceInsetX,
        top + cellH - faceInsetY
      )

      // Preserve the theme color; the shader supplies depth while rolling.
      paint.color = color
      paint.style = Paint.Style.FILL
      canvas.drawRoundRect(rect, cornerRadius, cornerRadius, paint)

      // Dynamic Text Scaling or Authentic Die Pips (1..6)
      paint.style = Paint.Style.FILL
      paint.color = textColor

      val pipCount = customSpec?.pipCount
      if (pipCount != null && pipCount in 1..6) {
        drawFacePips(canvas = canvas, rect = rect, pipCount = pipCount, paint = paint)
      } else {
        val maxTextWidth = rect.width() - horizontalPadding
        drawFaceLabel(
          canvas = canvas,
          rect = rect,
          rawText = text,
          maxTextWidth = maxTextWidth,
          paint = paint,
          allowMultiLine = hasCustomFaces
        )
      }
    }

    val textures = intArrayOf(textureId)
    if (textureId == 0) GLES20.glGenTextures(1, textures, 0)
    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textures[0])

    GLES20.glTexParameteri(
      GLES20.GL_TEXTURE_2D,
      GLES20.GL_TEXTURE_MIN_FILTER,
      GLES20.GL_LINEAR
    )
    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

    try {
      if (textureId == 0) GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
      else GLUtils.texSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, bitmap)
    } finally {
      bitmap.recycle()
    }

    return textures[0]
  }

  private fun drawFacePips(canvas: Canvas, rect: RectF, pipCount: Int, paint: Paint) {
    // Atlas cell is 1:1.5 vertically and maps onto a 1:1 square 3D face, so scaling rx/ry
    // proportionally to rect.width()/rect.height() yields true circles on the 3D cube.
    val radiusFraction = if (pipCount == 1) 0.145f else 0.102f
    val rx = rect.width() * radiusFraction
    val ry = rect.height() * radiusFraction
    val lo = 0.27f
    val mid = 0.50f
    val hi = 0.73f
    val points: List<Pair<Float, Float>> = when (pipCount) {
      1 -> listOf(mid to mid)
      2 -> listOf(lo to lo, hi to hi)
      3 -> listOf(lo to lo, mid to mid, hi to hi)
      4 -> listOf(lo to lo, hi to lo, lo to hi, hi to hi)
      5 -> listOf(lo to lo, hi to lo, mid to mid, lo to hi, hi to hi)
      else -> listOf(lo to lo, hi to lo, lo to mid, hi to mid, lo to hi, hi to hi)
    }
    for ([fx, fy] in points) {
      val cx = rect.left + rect.width() * fx
      val cy = rect.top + rect.height() * fy
      canvas.drawOval(cx - rx, cy - ry, cx + rx, cy + ry, paint)
    }
  }

  private fun drawFaceLabel(
    canvas: Canvas,
    rect: RectF,
    rawText: String,
    maxTextWidth: Float,
    paint: TextPaint,
    allowMultiLine: Boolean
  ) {
    val text = rawText.trim().ifEmpty { "?" }
    var singleLineSize = 85f
    paint.textSize = singleLineSize
    while (paint.measureText(text) > maxTextWidth && singleLineSize > 20f) {
      singleLineSize -= 2f
      paint.textSize = singleLineSize
    }

    if (allowMultiLine && singleLineSize < 42f && ' ' in text) {
      val split = splitBalancedTwoLines(text)
      if (split != null) {
        val [firstLine, secondLine] = split
        var twoLineSize = 60f
        paint.textSize = twoLineSize
        val maxHeight = rect.height() - 16f
        while (twoLineSize > 18f &&
          (maxOf(paint.measureText(firstLine), paint.measureText(secondLine)) > maxTextWidth ||
              (paint.descent() - paint.ascent()) * 2.15f > maxHeight)
        ) {
          twoLineSize -= 2f
          paint.textSize = twoLineSize
        }
        if (twoLineSize > singleLineSize + 4f) {
          val fittedFirst = ellipsizeFaceLine(firstLine, paint, maxTextWidth)
          val fittedSecond = ellipsizeFaceLine(secondLine, paint, maxTextWidth)
          val lineHeight = (paint.descent() - paint.ascent()) * 1.08f
          val baselineOffset = (paint.descent() + paint.ascent()) / 2f
          canvas.drawText(
            fittedFirst,
            rect.centerX(),
            rect.centerY() - lineHeight / 2f - baselineOffset,
            paint
          )
          canvas.drawText(
            fittedSecond,
            rect.centerX(),
            rect.centerY() + lineHeight / 2f - baselineOffset,
            paint
          )
          return
        }
        paint.textSize = singleLineSize
      }
    }

    val fitted = if (allowMultiLine) ellipsizeFaceLine(text, paint, maxTextWidth) else text
    val textBounds = android.graphics.Rect()
    paint.getTextBounds(fitted, 0, fitted.length, textBounds)
    val centerY = rect.centerY() - textBounds.centerY()
    canvas.drawText(fitted, rect.centerX(), centerY, paint)
  }

  private fun ellipsizeFaceLine(line: String, paint: TextPaint, maxWidth: Float): String =
    if (paint.measureText(line) > maxWidth) {
      TextUtils.ellipsize(line, paint, maxWidth, TextUtils.TruncateAt.END).toString()
    } else {
      line
    }

  private fun splitBalancedTwoLines(text: String): Pair<String, String>? {
    val normalized = text.replace(Regex("\\s+"), " ").trim()
    val mid = normalized.length / 2
    var bestSpace = -1
    var bestDistance = Int.MAX_VALUE
    for (i in 1 until normalized.lastIndex) {
      if (normalized[i] == ' ') {
        val distance = kotlin.math.abs(i - mid)
        if (distance < bestDistance) {
          bestDistance = distance
          bestSpace = i
        }
      }
    }
    if (bestSpace <= 0) return null
    val first = normalized.substring(0, bestSpace).trim()
    val second = normalized.substring(bestSpace + 1).trim()
    return if (first.isNotEmpty() && second.isNotEmpty()) first to second else null
  }

  fun draw(vPMatrix: FloatArray, rotationMatrix: FloatArray) {
    GLES20.glUseProgram(program)

    val positionHandle = GLES20.glGetAttribLocation(program, "vPosition")
    GLES20.glEnableVertexAttribArray(positionHandle)
    GLES20.glVertexAttribPointer(positionHandle, 3, GLES20.GL_FLOAT, false, 0, vertexBuffer)

    val normalHandle = GLES20.glGetAttribLocation(program, "vNormal")
    GLES20.glEnableVertexAttribArray(normalHandle)
    GLES20.glVertexAttribPointer(normalHandle, 3, GLES20.GL_FLOAT, false, 0, normalBuffer)

    val texCoordHandle = GLES20.glGetAttribLocation(program, "vTexCoord")
    GLES20.glEnableVertexAttribArray(texCoordHandle)
    GLES20.glVertexAttribPointer(texCoordHandle, 2, GLES20.GL_FLOAT, false, 0, texCoordBuffer)

    val vPMatrixHandle = GLES20.glGetUniformLocation(program, "uVPMatrix")
    GLES20.glUniformMatrix4fv(vPMatrixHandle, 1, false, vPMatrix, 0)

    val rotationMatrixHandle = GLES20.glGetUniformLocation(program, "uRotationMatrix")
    GLES20.glUniformMatrix4fv(rotationMatrixHandle, 1, false, rotationMatrix, 0)

    val textureHandle = GLES20.glGetUniformLocation(program, "uTexture")
    GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
    GLES20.glUniform1i(textureHandle, 0)

    GLES20.glDrawElements(
      GLES20.GL_TRIANGLES,
      indexBuffer.capacity(),
      GLES20.GL_UNSIGNED_SHORT,
      indexBuffer
    )

    GLES20.glDisableVertexAttribArray(positionHandle)
    GLES20.glDisableVertexAttribArray(normalHandle)
    GLES20.glDisableVertexAttribArray(texCoordHandle)
  }

  private fun loadShader(type: Int, shaderCode: String): Int {
    return GLES20.glCreateShader(type).also { shader ->
      GLES20.glShaderSource(shader, shaderCode)
      GLES20.glCompileShader(shader)
    }
  }
}

private data class RoundedCubeMesh(
  val vertices: FloatArray,
  val normals: FloatArray,
  val texCoords: FloatArray,
  val indices: ShortArray
) {
  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (javaClass != other?.javaClass) return false

    other as RoundedCubeMesh

    if (!vertices.contentEquals(other.vertices)) return false
    if (!normals.contentEquals(other.normals)) return false
    if (!texCoords.contentEquals(other.texCoords)) return false
    if (!indices.contentEquals(other.indices)) return false

    return true
  }

  override fun hashCode(): Int {
    var result = vertices.contentHashCode()
    result = 31 * result + normals.contentHashCode()
    result = 31 * result + texCoords.contentHashCode()
    result = 31 * result + indices.contentHashCode()
    return result
  }
}

private fun createRoundedCubeMesh(
  faceVertices: FloatArray,
  faceTexCoords: FloatArray
): RoundedCubeMesh {
  val subdivisions = 32
  val verticesPerFace = (subdivisions + 1) * (subdivisions + 1)
  val vertices = FloatArray(6 * verticesPerFace * 3)
  val normals = FloatArray(vertices.size)
  val texCoords = FloatArray(6 * verticesPerFace * 2)
  val indices = ShortArray(6 * subdivisions * subdivisions * 6)
  val bevelRadius = DICE_BEVEL_RADIUS
  var indexOffset = 0

  fun interpolate(
    corner: Int,
    component: Int,
    u: Float,
    v: Float,
    values: FloatArray,
    size: Int
  ): Float {
    val start = corner * size + component
    val topLeft = values[start]
    val topRight = values[start + size]
    val bottomRight = values[start + size * 2]
    val bottomLeft = values[start + size * 3]
    val top = topLeft + (topRight - topLeft) * u
    val bottom = bottomLeft + (bottomRight - bottomLeft) * u
    return top + (bottom - top) * v
  }

  for (face in 0 until 6) {
    val firstVertex = face * verticesPerFace
    for (row in 0..subdivisions) {
      val v = row.toFloat() / subdivisions
      for (column in 0..subdivisions) {
        val u = column.toFloat() / subdivisions
        val vertex = firstVertex + row * (subdivisions + 1) + column
        val x = interpolate(face * 4, 0, u, v, faceVertices, 3)
        val y = interpolate(face * 4, 1, u, v, faceVertices, 3)
        val z = interpolate(face * 4, 2, u, v, faceVertices, 3)

        // Project the subdivided cube surface onto a rounded cube. The planar
        // face centers stay flat while the edges and corners curve smoothly.
        val innerLimit = 1f - bevelRadius
        val coreX = x.coerceIn(-innerLimit, innerLimit)
        val coreY = y.coerceIn(-innerLimit, innerLimit)
        val coreZ = z.coerceIn(-innerLimit, innerLimit)
        val normalX = x - coreX
        val normalY = y - coreY
        val normalZ = z - coreZ
        val normalLength = sqrt(normalX * normalX + normalY * normalY + normalZ * normalZ)
        val positionOffset = vertex * 3
        vertices[positionOffset] = coreX + normalX / normalLength * bevelRadius
        vertices[positionOffset + 1] = coreY + normalY / normalLength * bevelRadius
        vertices[positionOffset + 2] = coreZ + normalZ / normalLength * bevelRadius
        normals[positionOffset] = normalX / normalLength
        normals[positionOffset + 1] = normalY / normalLength
        normals[positionOffset + 2] = normalZ / normalLength

        val textureOffset = vertex * 2
        texCoords[textureOffset] = interpolate(face * 4, 0, u, v, faceTexCoords, 2)
        texCoords[textureOffset + 1] = interpolate(face * 4, 1, u, v, faceTexCoords, 2)
      }
    }

    for (row in 0 until subdivisions) {
      for (column in 0 until subdivisions) {
        val topLeft = firstVertex + row * (subdivisions + 1) + column
        val topRight = topLeft + 1
        val bottomLeft = topLeft + subdivisions + 1
        val bottomRight = bottomLeft + 1
        // Keep the outward-facing winding used by the original cube.
        indices[indexOffset++] = topLeft.toShort()
        indices[indexOffset++] = bottomLeft.toShort()
        indices[indexOffset++] = bottomRight.toShort()
        indices[indexOffset++] = topLeft.toShort()
        indices[indexOffset++] = bottomRight.toShort()
        indices[indexOffset++] = topRight.toShort()
      }
    }
  }

  return RoundedCubeMesh(vertices, normals, texCoords, indices)
}

private const val DICE_BEVEL_RADIUS = 0.18f
