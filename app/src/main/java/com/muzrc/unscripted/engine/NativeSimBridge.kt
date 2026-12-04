package com.muzrc.unscripted.engine

import java.security.SecureRandom
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * Penjana nombor rawak pantas (Xorshift64*) tanpa kunci kriptografi setiap tick.
 * Biji benih awal (seed) tetap dijana secara selamat daripada SecureRandom sekali sahaja.
 */
class FastRng(seed: Long = SecureRandom().nextLong()) {
    private var state: Long = if (seed == 0L) 0x5E3779B97F4A7C15L else seed
    private var hasSpareGaussian: Boolean = false
    private var spareGaussian: Double = 0.0

    private fun nextLongRaw(): Long {
        var x = state
        x = x xor (x ushr 12)
        x = x xor (x shl 25)
        x = x xor (x ushr 27)
        state = x
        return x * 0x2545F4914F6CDD1DL
    }

    fun nextInt(bound: Int): Int {
        if (bound <= 1) return 0
        return ((nextLongRaw() ushr 1) % bound.toLong()).toInt()
    }

    fun nextFloat(): Float = ((nextLongRaw() ushr 40).toInt()) * (1f / 16777216f)

    fun nextBoolean(): Boolean = (nextLongRaw() and 1L) != 0L

    fun nextGaussian(): Double {
        if (hasSpareGaussian) {
            hasSpareGaussian = false
            return spareGaussian
        }
        var u1: Double
        do {
            u1 = ((nextLongRaw() ushr 11).toDouble()) / 9007199254740992.0
        } while (u1 <= 1e-12)
        val u2 = ((nextLongRaw() ushr 11).toDouble()) / 9007199254740992.0
        val mag = sqrt(-2.0 * ln(u1))
        val angle = 6.283185307179586 * u2
        spareGaussian = mag * kotlin.math.sin(angle)
        hasSpareGaussian = true
        return mag * cos(angle)
    }
}

/**
 * Jambatan JNI ke teras natif Rust (libunscripted_native.so).
 * Jika pustaka .so belum dibina secara tempatan, enjin jatuh balik secara automatik ke Kotlin tanpa crash.
 */
object NativeSimBridge {
    @Volatile
    var isAvailable: Boolean = false
        private set

    init {
        isAvailable = try {
            System.loadLibrary("unscripted_native")
            nativePing() == 1
        } catch (_: Throwable) {
            false
        }
    }

    @JvmStatic
    external fun nativePing(): Int

    @JvmStatic
    external fun nativeSetTerrain(gridSize: Int, terrain: ByteArray): Boolean

    @JvmStatic
    external fun nativeComputeSettlerAuras(
        settlerCount: Int,
        sx: FloatArray,
        sy: FloatArray,
        structCount: Int,
        stX: FloatArray,
        stY: FloatArray,
        stType: IntArray,
        stFuel: FloatArray,
        outFlags: IntArray
    ): Boolean

    @JvmStatic
    external fun nativeStepSettlersMove(
        count: Int,
        dt: Float,
        gridSize: Int,
        bridgeCount: Int,
        brX: FloatArray,
        brY: FloatArray,
        crossingCount: Int,
        crX: FloatArray,
        crNy: FloatArray,
        crSy: FloatArray,
        sx: FloatArray,
        sy: FloatArray,
        tx: FloatArray,
        ty: FloatArray,
        speed: FloatArray,
        arrive: FloatArray,
        flags: IntArray,
        anim: FloatArray,
        outStatus: ByteArray
    ): Boolean

    @JvmStatic
    external fun nativeStepWildlife(
        count: Int,
        dt: Float,
        gridSize: Int,
        wx: FloatArray,
        wy: FloatArray,
        wtx: FloatArray,
        wty: FloatArray,
        wPred: ByteArray,
        defCount: Int,
        defX: FloatArray,
        defY: FloatArray,
        defR2: FloatArray
    ): Boolean

    @JvmStatic
    external fun nativeStepAmbientNpcs(
        count: Int,
        dt: Float,
        gridSize: Int,
        isNight: Boolean,
        bridgeCount: Int,
        brX: FloatArray,
        brY: FloatArray,
        npcX: FloatArray,
        npcY: FloatArray,
        npcTx: FloatArray,
        npcTy: FloatArray,
        npcHomeX: FloatArray,
        npcHomeY: FloatArray,
        npcState: ByteArray,
        npcTimer: FloatArray,
        npcPhase: FloatArray,
        outHelpedIndices: IntArray
    ): Int

    fun setTerrain(gridSize: Int, terrain: ByteArray) {
        if (!isAvailable) return
        try {
            nativeSetTerrain(gridSize, terrain)
        } catch (_: Throwable) {
            isAvailable = false
        }
    }

    fun computeSettlerAuras(
        settlerCount: Int,
        sx: FloatArray,
        sy: FloatArray,
        structCount: Int,
        stX: FloatArray,
        stY: FloatArray,
        stType: IntArray,
        stFuel: FloatArray,
        outFlags: IntArray
    ): Boolean {
        if (!isAvailable) return false
        return try {
            nativeComputeSettlerAuras(settlerCount, sx, sy, structCount, stX, stY, stType, stFuel, outFlags)
        } catch (_: Throwable) {
            isAvailable = false
            false
        }
    }

    fun stepSettlersMove(
        count: Int,
        dt: Float,
        gridSize: Int,
        bridgeCount: Int,
        brX: FloatArray,
        brY: FloatArray,
        crossingCount: Int,
        crX: FloatArray,
        crNy: FloatArray,
        crSy: FloatArray,
        sx: FloatArray,
        sy: FloatArray,
        tx: FloatArray,
        ty: FloatArray,
        speed: FloatArray,
        arrive: FloatArray,
        flags: IntArray,
        anim: FloatArray,
        outStatus: ByteArray
    ): Boolean {
        if (!isAvailable) return false
        return try {
            nativeStepSettlersMove(
                count, dt, gridSize,
                bridgeCount, brX, brY,
                crossingCount, crX, crNy, crSy,
                sx, sy, tx, ty, speed, arrive, flags, anim, outStatus
            )
        } catch (_: Throwable) {
            isAvailable = false
            false
        }
    }

    fun stepWildlife(
        count: Int,
        dt: Float,
        gridSize: Int,
        wx: FloatArray,
        wy: FloatArray,
        wtx: FloatArray,
        wty: FloatArray,
        wPred: ByteArray,
        defCount: Int,
        defX: FloatArray,
        defY: FloatArray,
        defR2: FloatArray
    ): Boolean {
        if (!isAvailable) return false
        return try {
            nativeStepWildlife(
                count, dt, gridSize,
                wx, wy, wtx, wty, wPred,
                defCount, defX, defY, defR2
            )
        } catch (_: Throwable) {
            isAvailable = false
            false
        }
    }

    fun stepAmbientNpcs(
        count: Int,
        dt: Float,
        gridSize: Int,
        isNight: Boolean,
        bridgeCount: Int,
        brX: FloatArray,
        brY: FloatArray,
        npcX: FloatArray,
        npcY: FloatArray,
        npcTx: FloatArray,
        npcTy: FloatArray,
        npcHomeX: FloatArray,
        npcHomeY: FloatArray,
        npcState: ByteArray,
        npcTimer: FloatArray,
        npcPhase: FloatArray,
        outHelpedIndices: IntArray
    ): Int {
        if (!isAvailable) return -1
        return try {
            nativeStepAmbientNpcs(
                count, dt, gridSize, isNight,
                bridgeCount, brX, brY,
                npcX, npcY, npcTx, npcTy, npcHomeX, npcHomeY,
                npcState, npcTimer, npcPhase, outHelpedIndices
            )
        } catch (_: Throwable) {
            isAvailable = false
            -1
        }
    }
}
