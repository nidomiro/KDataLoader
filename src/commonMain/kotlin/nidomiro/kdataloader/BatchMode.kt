package nidomiro.kdataloader

sealed class BatchMode {
    /**
     * Load data in batches of [batchSize]
     */
    data class LoadInBatch(val batchSize: Int? = null) : BatchMode() {
        init {
            require(batchSize == null || batchSize > 0) { "batchSize must be greater than 0 or null, was $batchSize" }
        }
    }

    /**
     * Load everything immediately
     */
    object LoadImmediately : BatchMode()
}