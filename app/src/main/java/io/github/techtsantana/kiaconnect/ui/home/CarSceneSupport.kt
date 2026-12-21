package io.github.techtsantana.kiaconnect.ui.home

/** Cómo se pinta el coche de Inicio (#27): en 3D o con la silueta plana de #21. */
enum class CarViewMode { SCENE_3D, DIAGRAM_2D }

/**
 * Cuándo se puede usar el motor 3D (#27). Kotlin puro. La silueta 2D sale sin OpenGL ES 3.0, en móviles de poca RAM, si
 * el arranque anterior del motor no terminó (marca de arranque: un fallo nativo no se puede capturar) o si ha fallado en
 * esta visita.
 */
object CarSceneSupport {
    /** OpenGL ES 3.0, como lo da `ConfigurationInfo.reqGlEsVersion`. */
    const val MIN_GLES = 0x30000

    fun mode(glEsVersion: Int, lowRam: Boolean, pendingMark: Boolean, initFailed: Boolean): CarViewMode =
        if (glEsVersion >= MIN_GLES && !lowRam && !pendingMark && !initFailed) CarViewMode.SCENE_3D else CarViewMode.DIAGRAM_2D
}

/**
 * Planificador del render bajo demanda (#27): solo se piden frames mientras algo cambia (giro, estado, tamaño, tema o
 * carga) y unos pocos más para que se asiente; quieto, no se pide ninguno.
 */
class RenderScheduler {
    private var pending = SETTLE_FRAMES
    private var loading = false

    /** Cambio de giro, estado, tamaño o tema. */
    fun invalidate() {
        pending = SETTLE_FRAMES
    }

    /** Progreso de la carga: por debajo de 1 sigue pidiendo frames. */
    fun onLoading(progress: Float) {
        loading = progress < 1f
        if (!loading) pending = SETTLE_FRAMES
    }

    /** Tras pintar un frame: true si hace falta otro. */
    fun onFrameRendered(): Boolean {
        if (loading) return true
        if (pending > 0) pending--
        return pending > 0
    }

    /** true si hay trabajo pendiente sin haber pintado aún. */
    fun wantsFrame(): Boolean = loading || pending > 0

    companion object {
        const val SETTLE_FRAMES = 3
    }
}
