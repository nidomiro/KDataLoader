package nidomiro.kdataloader

/**
 * A [DataLoader] that dispatches on its own, see [TimedAutoDispatcherDataLoaderOptions] for when.
 * Its timers and dispatches run in the scope it was created with (its job and dispatcher):
 * cancelling that scope cancels the loader, [cancel] stops only the loader. Created by
 * `timedDataLoader` and `timedDataLoaderFactory`.
 */
public interface TimedDataLoader<K, R> : DataLoader<K, R> {

    override val options: TimedAutoDispatcherDataLoaderOptions<K, R>

    /** Stops the timers and dispatches the loads queued so far; afterwards new loads fail. */
    public suspend fun cancel()
}
