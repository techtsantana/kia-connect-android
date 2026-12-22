package io.github.techtsantana.kiaconnect.ui.home

import android.app.ActivityManager
import android.content.Context
import android.view.Choreographer
import android.view.Surface
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.android.filament.Camera
import com.google.android.filament.ColorGrading
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.Filament
import com.google.android.filament.IndirectLight
import com.google.android.filament.LightManager
import com.google.android.filament.MaterialInstance
import com.google.android.filament.Renderer
import com.google.android.filament.Scene
import com.google.android.filament.SwapChain
import com.google.android.filament.Texture
import com.google.android.filament.ToneMapper
import com.google.android.filament.View
import com.google.android.filament.Viewport
import com.google.android.filament.android.UiHelper
import com.google.android.filament.gltfio.AssetLoader
import com.google.android.filament.gltfio.FilamentAsset
import com.google.android.filament.gltfio.Gltfio
import com.google.android.filament.gltfio.ResourceLoader
import com.google.android.filament.gltfio.UbershaderProvider
import io.github.techtsantana.kiaconnect.R
import io.github.techtsantana.kiaconnect.ui.theme.AppColors
import io.github.techtsantana.kiaconnect.ui.theme.Palette
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

/**
 * El coche en 3D de Inicio (#27), con Filament 1.82.0. Es el único fichero que usa Filament
 * (UiRulesTest.filamentOnlyInCarScene). Pinta en un `TextureView`, que se compone dentro de la ventana: le alcanza la
 * marca de ventana segura igual que al resto de la UI. El motor se crea al entrar en Inicio y se destruye al salir; los
 * frames se piden solo cuando [RenderScheduler] lo dice (nada de bucle continuo) y se dejan de pedir con la app en
 * segundo plano. Solo se carga el recurso `car_v1.glb`, el modelo propio empaquetado; al motor solo le llegan colores y
 * ángulos, ningún dato del coche ni de la cuenta. Si el arranque falla con una excepción, se llama a [onFailed] y
 * Inicio pasa a la silueta 2D; la marca de arranque queda puesta. La marca solo se borra cuando el driver ha ejecutado el
 * primer frame con el modelo (`engine.flushAndWait()` justo antes).
 */
@Composable
internal fun CarScene(
    looks: Map<CarPart, PartLook>,
    camera: OrbitCamera,
    palette: Palette,
    onFailed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val failed = rememberUpdatedState(onFailed)
    // El motor se crea en el efecto, no en la composición: solo existe si la composición se aplica, y su onDispose
    // lo destruye siempre (revisión de #27, hallazgo 3).
    var scene by remember { mutableStateOf<CarRenderer?>(null) }
    // El entorno se crea una vez, con el motor: un cambio de tema del sistema recrea la actividad y, con ella, el motor (#30).
    val floorScale = if (isLight(palette)) CarEnvironment.FLOOR_SCALE_LIGHT_THEME else 1f
    DisposableEffect(floorScale) {
        val created = CarRenderer.create(context, floorScale)
        if (created == null) failed.value() else scene = created
        onDispose {
            scene = null
            created?.destroy()
        }
    }
    val current = scene ?: return
    // El observador sigue al LifecycleOwner actual sin destruir el motor (hallazgo 4).
    DisposableEffect(current, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> current.start()
                Lifecycle.Event.ON_STOP -> current.stop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    SideEffect { current.update(looks, camera, palette) }
    key(current) {
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).apply {
                    isOpaque = false
                    importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                    current.attach(this)
                }
            },
            modifier = modifier,
        )
    }
}

private fun isLight(palette: Palette): Boolean = palette === AppColors.Light

/** Silueta 2D o coche 3D según el móvil y la marca de arranque (#27). */
@Composable
internal fun rememberCarViewMode(): CarViewMode {
    val context = LocalContext.current
    return remember(context) {
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val gles = manager?.deviceConfigurationInfo?.reqGlEsVersion ?: 0
        val lowRam = manager?.isLowRamDevice ?: true
        CarSceneSupport.mode(gles, lowRam, CarSceneGuard.isPending(context), initFailed = false)
    }
}

/**
 * Marca de arranque (#27, P7): un fichero **vacío** `car3d_pending` en `noBackupFilesDir` (fuera del backup), sin
 * datos. Se crea antes de arrancar el motor y se borra tras el primer frame con el modelo cargado o al cerrar el motor
 * sin fallos; si la app se cierra en código nativo, queda puesta y el siguiente arranque usa la silueta 2D. «Volver a
 * probar el coche en 3D» (Ajustes) la borra. Solo se crea, se consulta y se borra (UiRulesTest.carSceneGuardOnlyMarks).
 */
internal object CarSceneGuard {
    fun isPending(context: Context): Boolean = mark(context).exists()

    /** false si no se ha podido crear: entonces no se arranca el motor. */
    fun markPending(context: Context): Boolean = try {
        val file = mark(context)
        file.exists() || file.createNewFile()
    } catch (e: IOException) {
        false
    }

    fun clear(context: Context) {
        mark(context).delete()
    }

    private fun mark(context: Context): File = File(context.noBackupFilesDir, "car3d_pending")
}

/** Todo lo de Filament de una visita a Inicio. Se usa solo desde el hilo principal. */
private class CarRenderer private constructor(
    private val context: Context,
    private val engine: Engine,
    private val renderer: Renderer,
    private val scene: Scene,
    private val view: View,
    private val cameraEntity: Int,
    private val camera: Camera,
    private val sun: Int,
    private val indirectLight: IndirectLight,
    private val reflections: Texture,
    private val colorGrading: ColorGrading,
    private val materials: UbershaderProvider,
    private val assetLoader: AssetLoader,
    private val resourceLoader: ResourceLoader,
    private val asset: FilamentAsset,
    // Dueños de memoria nativa sin otra referencia: si el recolector los finaliza durante un build(), el motor lee memoria liberada.
    @Suppress("unused") private val nativeOwners: List<Any>,
) {
    private val scheduler = RenderScheduler()
    private val uiHelper = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK)
    private val choreographer = Choreographer.getInstance()
    private val parts: Map<CarPart, MaterialInstance> = CarPart.entries.mapNotNull { part -> instanceOf(part.name)?.let { part to it } }.toMap()
    private val decorPaint = listOfNotNull(instanceOf("BODY"), instanceOf("ROOF")) +
        listOfNotNull(instanceOf("MIRROR_LEFT"), instanceOf("MIRROR_RIGHT"))
    private val shadow = instanceOf("SHADOW")
    private val rims = listOf("RIM_FRONT_LEFT", "RIM_FRONT_RIGHT").mapNotNull { instanceOf(it) } +
        listOf("RIM_REAR_LEFT", "RIM_REAR_RIGHT").mapNotNull { instanceOf(it) }
    private var swapChain: SwapChain? = null
    private var aspect = 1f
    private var started = true
    private var posted = false
    private var destroyed = false
    private var firstFrame = false
    private var lastLooks: Map<CarPart, PartLook>? = null
    private var lastCamera: OrbitCamera? = null
    private var lastPalette: Palette? = null

    private val frame = Choreographer.FrameCallback { frameTimeNanos -> onFrame(frameTimeNanos) }

    init {
        instanceOf("LAMP_FRONT")?.setParameter("emissiveStrength", LAMP_FRONT_STRENGTH)
        instanceOf("LAMP_REAR")?.setParameter("emissiveStrength", LAMP_REAR_STRENGTH)
        uiHelper.setOpaque(false)
        uiHelper.setRenderCallback(object : UiHelper.RendererCallback {
            override fun onNativeWindowChanged(surface: Surface) {
                swapChain?.let { engine.destroySwapChain(it) }
                swapChain = engine.createSwapChain(surface, uiHelper.swapChainFlags)
                invalidate()
            }

            override fun onDetachedFromSurface() {
                swapChain?.let {
                    engine.destroySwapChain(it)
                    engine.flushAndWait()
                }
                swapChain = null
            }

            override fun onResized(width: Int, height: Int) {
                view.setViewport(Viewport(0, 0, width, height))
                aspect = if (height > 0) width.toFloat() / height else 1f
                applyCamera()
                invalidate()
            }
        })
    }

    fun attach(textureView: TextureView) {
        if (!destroyed) uiHelper.attachTo(textureView)
    }

    fun update(looks: Map<CarPart, PartLook>, orbit: OrbitCamera, palette: Palette) {
        if (destroyed) return
        if (looks != lastLooks || palette != lastPalette) {
            lastLooks = looks
            lastPalette = palette
            applyLooks(looks, palette)
            invalidate()
        }
        if (orbit != lastCamera) {
            lastCamera = orbit
            applyCamera()
            invalidate()
        }
    }

    fun start() {
        started = true
        invalidate()
    }

    fun stop() {
        started = false
        if (posted) choreographer.removeFrameCallback(frame)
        posted = false
    }

    private fun invalidate() {
        scheduler.invalidate()
        requestFrame()
    }

    /** El único sitio que pide frames: solo si el planificador quiere uno. */
    private fun requestFrame() {
        if (destroyed || !started || posted || !scheduler.wantsFrame()) return
        posted = true
        choreographer.postFrameCallback(frame)
    }

    private fun onFrame(frameTimeNanos: Long) {
        posted = false
        if (destroyed || !started) return
        val chain = swapChain
        if (chain != null && uiHelper.isReadyToRender && renderer.beginFrame(chain, frameTimeNanos)) {
            renderer.render(view)
            renderer.endFrame()
            if (!firstFrame) {
                firstFrame = true
                // La marca solo se borra cuando el driver ha ejecutado de verdad este primer frame (compilación de los
                // shaders y primer dibujo, en su propio hilo): flushAndWait bloquea hasta entonces, una sola vez.
                engine.flushAndWait()
                CarSceneGuard.clear(context)
            }
            if (scheduler.onFrameRendered()) requestFrame()
        } else if (chain != null) {
            requestFrame()
        }
    }

    private fun applyCamera() {
        val orbit = lastCamera ?: return
        val eye = CarSceneModel.eye(orbit)
        val target = CarSceneModel.TARGET
        camera.lookAt(
            eye.x.toDouble(), eye.y.toDouble(), eye.z.toDouble(),
            target.x.toDouble(), target.y.toDouble(), target.z.toDouble(),
            0.0, 1.0, 0.0,
        )
        camera.setProjection(
            orbit.fovDeg.toDouble(),
            aspect.toDouble(),
            CarSceneModel.NEAR.toDouble(),
            CarSceneModel.FAR.toDouble(),
            Camera.Fov.VERTICAL,
        )
    }

    /** Fija siempre todos los parámetros que cambian con el estado: un material conserva el último valor que se le dio. */
    private fun applyLooks(looks: Map<CarPart, PartLook>, palette: Palette) {
        for ((part, instance) in parts) {
            val look = looks[part] ?: CarSceneModel.look(part, null, palette)
            val base = AppColors.toLinear(look.baseColor)
            val alpha = if (look.visible) base[3] else 0f
            instance.setParameter("baseColorFactor", base[0], base[1], base[2], alpha)
            val emissive = look.emissive?.let { AppColors.toLinear(it) } ?: floatArrayOf(0f, 0f, 0f, 1f)
            instance.setParameter("emissiveFactor", emissive[0], emissive[1], emissive[2])
            instance.setParameter("emissiveStrength", look.emissiveStrength)
            val opaque = alpha >= OPAQUE_ALPHA
            when (part) {
                in TIRE_PARTS -> instance.setParameter("roughnessFactor", if (look.ghost) 1f else TIRE_ROUGHNESS)
                // El techo solar sin dato va como el techo; con dato, como el resto de los cristales.
                in GLASS_PARTS -> instance.setParameter("roughnessFactor", if (opaque) PAINT_ROUGHNESS else GLASS_ROUGHNESS)
                else -> applyPaint(instance, primer = look.ghost)
            }
            // Las piezas opacas escriben profundidad; el cristal, no (se ve lo que hay detrás).
            instance.setDepthWrite(opaque)
        }
        val paint = AppColors.toLinear(palette.carPaint)
        decorPaint.forEach {
            it.setParameter("baseColorFactor", paint[0], paint[1], paint[2], 1f)
            applyPaint(it, primer = false)
        }
        val rim = AppColors.toLinear(palette.carRim)
        rims.forEach { it.setParameter("baseColorFactor", rim[0], rim[1], rim[2], 1f) }
        shadow?.setParameter("baseColorFactor", 0f, 0f, 0f, if (isLight(palette)) SHADOW_ALPHA_LIGHT else SHADOW_ALPHA_DARK)
    }

    /** Pintura brillante, o imprimación mate sin barniz en una pieza sin dato (#30). */
    private fun applyPaint(instance: MaterialInstance, primer: Boolean) {
        instance.setParameter("roughnessFactor", if (primer) PRIMER_ROUGHNESS else PAINT_ROUGHNESS)
        instance.setParameter("clearCoatFactor", if (primer) 0f else PAINT_CLEARCOAT)
    }

    private fun instanceOf(name: String): MaterialInstance? {
        val entity = asset.getFirstEntityByName(name)
        if (entity == 0) return null
        val manager = engine.renderableManager
        val instance = manager.getInstance(entity)
        if (instance == 0) return null
        return manager.getMaterialInstanceAt(instance, 0)
    }

    /** Orden de los ejemplos de Filament: superficie, recursos del modelo, luces, vista, escena, cámara, motor. */
    fun destroy() {
        if (destroyed) return
        stop()
        destroyed = true
        uiHelper.detach()
        swapChain?.let { engine.destroySwapChain(it) }
        swapChain = null
        assetLoader.destroyAsset(asset)
        resourceLoader.destroy()
        assetLoader.destroy()
        materials.destroyMaterials()
        materials.destroy()
        engine.destroyEntity(sun)
        EntityManager.get().destroy(sun)
        engine.destroyIndirectLight(indirectLight)
        engine.destroyTexture(reflections)
        engine.destroyRenderer(renderer)
        engine.destroyView(view)
        engine.destroyColorGrading(colorGrading)
        engine.destroyScene(scene)
        engine.destroyCameraComponent(cameraEntity)
        EntityManager.get().destroy(cameraEntity)
        engine.destroy()
        // engine.destroy() espera a que el driver termine todo lo enviado: si se llega aquí, el proceso no se ha caído
        // en el motor y se puede quitar la marca (aunque no llegara a pintarse ningún frame).
        CarSceneGuard.clear(context)
    }

    companion object {
        private const val OPAQUE_ALPHA = 0.99f

        // Luz del estudio de las muestras (#30). Con setExposure(16, 1/125, 100) la exposición es 1/38 400, así que con esta
        // intensidad una radiancia v del entorno llega como v a la pantalla. Es un cálculo: se calibra en un móvil real.
        private const val IBL_INTENSITY = 38_400f
        private const val SUN_LUX = 49_500f

        /** Hacia dónde va la luz del sol: lo contrario de [CarEnvironment.SUN_TOWARDS], normalizado. */
        private val SUN_DIRECTION: FloatArray = CarEnvironment.SUN_TOWARDS.let { v ->
            val length = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2])
            FloatArray(3) { -v[it] / length }
        }

        // El emisivo de gltfio no pasa por la exposición: estos valores son brillo en pantalla.
        private const val LAMP_FRONT_STRENGTH = 0.83f
        private const val LAMP_REAR_STRENGTH = 0.125f

        private const val PAINT_ROUGHNESS = 0.30f
        private const val PAINT_CLEARCOAT = 1.0f
        private const val PRIMER_ROUGHNESS = 0.75f
        private const val TIRE_ROUGHNESS = 0.55f
        private const val GLASS_ROUGHNESS = 0.03f

        /** Escala del alfa de la sombra del modelo en cada tema. */
        private const val SHADOW_ALPHA_DARK = 1.0f
        private const val SHADOW_ALPHA_LIGHT = 1.0f

        private val TIRE_PARTS = CarPart.entries.filter { it.name.startsWith("TIRE_") }.toSet()
        private val GLASS_PARTS = CarPart.entries.filter { it.name.startsWith("WINDOW_") }.toSet() + CarPart.SUNROOF

        /** null si no hay marca de arranque posible o si el motor no arranca (la excepción no se guarda ni se imprime). */
        fun create(context: Context, floorScale: Float): CarRenderer? {
            if (!CarSceneGuard.markPending(context)) return null
            var engine: Engine? = null
            val nativeOwners = mutableListOf<Any>()
            return try {
                Filament.init()
                Gltfio.init()
                val built = Engine.Builder().also { nativeOwners += it }.backend(Engine.Backend.OPENGL).build()
                engine = built
                build(context, built, floorScale, nativeOwners)
            } catch (e: UnsatisfiedLinkError) {
                engine?.destroy()
                null
            } catch (e: RuntimeException) {
                engine?.destroy()
                null
            }
        }

        private fun build(context: Context, engine: Engine, floorScale: Float, nativeOwners: MutableList<Any>): CarRenderer {
            val renderer = engine.createRenderer()
            renderer.setClearOptions(Renderer.ClearOptions(0.0, 0.0, 0.0, 0.0, 0, true, true))
            val scene = engine.createScene()
            val view = engine.createView()
            val entities = EntityManager.get()
            val cameraEntity = entities.create()
            val camera = engine.createCamera(cameraEntity)
            view.setScene(scene)
            view.setCamera(camera)
            view.setBlendMode(View.BlendMode.TRANSLUCENT)
            view.setAntiAliasing(View.AntiAliasing.NONE)
            val multiSample = View.MultiSampleAntiAliasingOptions()
            multiSample.enabled = true
            multiSample.sampleCount = 4
            view.setMultiSampleAntiAliasingOptions(multiSample)
            // Sin sombras dinámicas: nada las recibe. La oclusión y la sombra de contacto van en el modelo.
            view.setShadowingEnabled(false)
            val toneMapper = ToneMapper.PBRNeutral().also { nativeOwners += it }
            val colorGrading = ColorGrading.Builder().also { nativeOwners += it }.toneMapper(toneMapper).build(engine)
            view.setColorGrading(colorGrading)
            camera.setExposure(16f, 1f / 125f, 100f)

            val sun = entities.create()
            LightManager.Builder(LightManager.Type.SUN).also { nativeOwners += it }
                .color(1f, 0.98f, 0.95f)
                .intensity(SUN_LUX)
                .direction(SUN_DIRECTION[0], SUN_DIRECTION[1], SUN_DIRECTION[2])
                .castShadows(false)
                .build(engine, sun)
            scene.addEntity(sun)
            val reflections = Texture.Builder().also { nativeOwners += it }
                .width(CarEnvironment.FACE_SIZE)
                .height(CarEnvironment.FACE_SIZE)
                .levels(CarEnvironment.LEVELS)
                .sampler(Texture.Sampler.SAMPLER_CUBEMAP)
                .format(Texture.InternalFormat.R11F_G11F_B10F)
                .build(engine)
            for (level in 0 until CarEnvironment.LEVELS) {
                val faces = CarEnvironment.faces(level, floorScale)
                val side = CarEnvironment.FACE_SIZE shr level
                // La subida es asíncrona: un búfer nuevo por nivel, que no se reutiliza.
                val texels = ByteBuffer.allocateDirect(faces.size * Float.SIZE_BYTES).order(ByteOrder.nativeOrder()).asFloatBuffer()
                texels.put(faces)
                texels.flip()
                val pixels = Texture.PixelBufferDescriptor(texels, Texture.Format.RGB, Texture.Type.FLOAT)
                reflections.setImage(engine, level, 0, 0, 0, side, side, 6, pixels)
            }
            val indirectLight = IndirectLight.Builder().also { nativeOwners += it }
                .reflections(reflections)
                .radiance(3, CarEnvironment.toEngineBasis(CarEnvironment.radianceSh(floorScale)))
                .intensity(IBL_INTENSITY)
                .build(engine)
            scene.setIndirectLight(indirectLight)

            val bytes = context.resources.openRawResource(R.raw.car_v1).use { it.readBytes() }
            val buffer = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder())
            buffer.put(bytes)
            buffer.flip()
            val materials = UbershaderProvider(engine)
            val assetLoader = AssetLoader(engine, materials, entities)
            val asset = assetLoader.createAsset(buffer) ?: throw IllegalStateException()
            val resourceLoader = ResourceLoader(engine)
            resourceLoader.loadResources(asset)
            asset.releaseSourceData()
            scene.addEntities(asset.entities)
            return CarRenderer(
                context, engine, renderer, scene, view, cameraEntity, camera, sun, indirectLight, reflections,
                colorGrading, materials, assetLoader, resourceLoader, asset, nativeOwners,
            )
        }
    }
}
