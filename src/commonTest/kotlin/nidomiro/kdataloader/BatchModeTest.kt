package nidomiro.kdataloader

import assertk.assertFailure
import assertk.assertThat
import assertk.assertions.hasClass
import assertk.assertions.isEqualTo
import kotlin.test.Test

class BatchModeTest {

    @Test
    fun loadInBatch_rejects_zero_batchSize() {
        assertFailure { BatchMode.LoadInBatch(0) }.hasClass(IllegalArgumentException::class)
    }

    @Test
    fun loadInBatch_rejects_negative_batchSize() {
        assertFailure { BatchMode.LoadInBatch(-1) }.hasClass(IllegalArgumentException::class)
    }

    @Test
    fun loadInBatch_accepts_null_and_positive_batchSize() {
        assertThat(BatchMode.LoadInBatch(null)).isEqualTo(BatchMode.LoadInBatch())
        assertThat(BatchMode.LoadInBatch(1).batchSize).isEqualTo(1)
    }
}
