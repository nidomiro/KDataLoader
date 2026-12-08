package nidomiro.kdataloader

public sealed class ExecutionResult<out T> {
    public data class Success<out T>(val value: T) : ExecutionResult<T>()

    public data class Failure(val throwable: Throwable) : ExecutionResult<Nothing>()
}
