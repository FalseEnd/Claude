package tw.xiaoliangkou.app.data

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Response
import java.io.IOException
import kotlin.coroutines.resumeWithException

/** 畫面離開或換查詢時中止連線。回應和解析都留在 OkHttp 的工作執行緒。 */
internal suspend fun <T> Call.awaitRead(read: (Response) -> T): T = suspendCancellableCoroutine { cont ->
    cont.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) = cont.resumeWithException(e)
        override fun onResponse(call: Call, response: Response) {
            cont.resumeWith(runCatching { response.use(read) })
        }
    })
}
