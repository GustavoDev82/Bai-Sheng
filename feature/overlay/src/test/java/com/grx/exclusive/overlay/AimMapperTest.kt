package com.grx.exclusive.overlay

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AimMapperTest {

    @Test
    fun `escala px por 360 converte deltas proporcionalmente`() {
        val mapper = AimMapper(
            AimProfile(fingerPxPer360 = 160f, gamePxPer360 = 320f)
        )

        val (dx, dy) = mapper.map(10f, 4f)

        assertEquals(20f, dx, 1e-4f)
        assertEquals(8f, dy, 1e-4f)
    }

    @Test
    fun `perfil padrao mantem escala unitaria`() {
        val mapper = AimMapper(AimProfile())

        val (dx, dy) = mapper.map(12f, 9f)

        assertEquals(12f, dx, 1e-4f)
        assertEquals(9f, dy, 1e-4f)
    }

    @Test
    fun `gesto horizontal dentro do cone trava eixo X`() {
        val mapper = AimMapper(AimProfile())

        val (dx, dy) = mapper.map(10f, 1f)

        assertEquals(AimMapper.Axis.X, mapper.lockedAxis)
        assertEquals(10f, dx, 1e-4f)
        assertEquals(0f, dy, 1e-4f)
    }

    @Test
    fun `gesto vertical dentro do cone trava eixo Y`() {
        val mapper = AimMapper(AimProfile())

        val (dx, dy) = mapper.map(1f, 10f)

        assertEquals(AimMapper.Axis.Y, mapper.lockedAxis)
        assertEquals(0f, dx, 1e-4f)
        assertEquals(10f, dy, 1e-4f)
    }

    @Test
    fun `lock X persiste dentro da histerese e libera fora dela`() {
        val mapper = AimMapper(AimProfile())

        mapper.map(10f, 1f)
        assertEquals(AimMapper.Axis.X, mapper.lockedAxis)

        // 25° entre enter (20°) e exit (30°): X permanece travado.
        mapper.map(10f, 5f)
        assertEquals(AimMapper.Axis.X, mapper.lockedAxis)

        // 45°: além do exit, libera o eixo.
        mapper.map(10f, 10f)
        assertEquals(AimMapper.Axis.NONE, mapper.lockedAxis)
    }

    @Test
    fun `lock Y persiste ate voltar dentro da histerese`() {
        val mapper = AimMapper(AimProfile())

        mapper.map(1f, 10f)
        assertEquals(AimMapper.Axis.Y, mapper.lockedAxis)

        // 65° entre 90-exit (60°) e 90-enter (70°): Y permanece travado.
        mapper.map(5f, 10f)
        assertEquals(AimMapper.Axis.Y, mapper.lockedAxis)

        // 45°: abaixo de 90-exit, libera.
        mapper.map(10f, 10f)
        assertEquals(AimMapper.Axis.NONE, mapper.lockedAxis)
    }

    @Test
    fun `delta nulo preserva o lock e nao injeta movimento`() {
        val mapper = AimMapper(AimProfile())

        mapper.map(10f, 1f)
        val (dx, dy) = mapper.map(0f, 0f)

        assertEquals(AimMapper.Axis.X, mapper.lockedAxis)
        assertEquals(0f, dx, 1e-4f)
        assertEquals(0f, dy, 1e-4f)
    }

    @Test
    fun `reset libera o eixo travado`() {
        val mapper = AimMapper(AimProfile())

        mapper.map(10f, 1f)
        mapper.reset()

        assertEquals(AimMapper.Axis.NONE, mapper.lockedAxis)
    }

    @Test
    fun `delta nao finito nao altera estado e nao injeta`() {
        val mapper = AimMapper(AimProfile())

        val (dx, dy) = mapper.map(Float.NaN, 5f)

        assertEquals(0f, dx)
        assertEquals(0f, dy)
        assertEquals(AimMapper.Axis.NONE, mapper.lockedAxis)
    }

    @Test
    fun `escala aplica depois do lock sem duplicar componente cortada`() {
        val mapper = AimMapper(AimProfile(fingerPxPer360 = 640f, gamePxPer360 = 320f))

        val (dx, dy) = mapper.map(8f, 0.5f)

        assertEquals(AimMapper.Axis.X, mapper.lockedAxis)
        assertEquals(4f, dx, 1e-4f)
        assertEquals(0f, dy, 1e-4f)
        assertTrue(abs(dy) < 1e-4f)
    }
}
