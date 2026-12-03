package io.legado.app.web

import android.graphics.Bitmap
import fi.iki.elonen.NanoHTTPD
import io.legado.app.api.ReturnData
import io.legado.app.api.controller.BackupController
import io.legado.app.api.controller.BookController
import io.legado.app.api.controller.BookSourceController
import io.legado.app.api.controller.ReplaceRuleController
import io.legado.app.api.controller.RssSourceController
import io.legado.app.constant.ReadConstants
import io.legado.app.help.config.AppConfig
import io.legado.app.help.coroutine.Coroutine
import io.legado.app.service.WebService
import io.legado.app.utils.GSON
import io.legado.app.utils.LogUtils
import io.legado.app.web.utils.AssetsWeb
import kotlinx.coroutines.runBlocking
import okio.Pipe
import okio.buffer
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.FileNotFoundException
import java.net.URLDecoder

internal class HttpServer(
    bindAddress: String,
    port: Int,
    private val pairing: WebPairing,
    localAddresses: () -> Set<String>,
) : NanoHTTPD(bindAddress, port) {
    private val assetsWeb by lazy { AssetsWeb("web") }
    private val requestPolicy = WebRequestPolicy(port, localAddresses = localAddresses)

    init {
        setAsyncRunner(BoundedWebConnections(16))
    }

    private val apiPaths = setOf(
        "/getBookSource", "/getBookSources",
        "/getBookshelf", "/getChapterList", "/refreshToc", "/getBookContent",
        "/cover", "/image", "/getReadConfig",
        "/getRssSource", "/getRssSources",
        "/getReplaceRules", "/backupPreview", "/backup", "/backup/",
        "/saveBookSource", "/saveBookSources", "/deleteBookSources",
        "/saveBook", "/deleteBook", "/saveBookProgress", "/addLocalBook", "/saveReadConfig",
        "/saveRssSource", "/saveRssSources", "/deleteRssSources",
        "/saveReplaceRule", "/deleteReplaceRule", "/testReplaceRule"
    )

    private fun isApiRequest(uri: String): Boolean = uri in apiPaths

    private fun checkAuth(session: IHTTPSession): Response? {
        if (!AppConfig.webServiceAuthEnabled) return null
        if (!pairing.isAuthorized(session, AppConfig.webServiceToken)) {
            return webError(
                Response.Status.UNAUTHORIZED,
                "Unauthorized: invalid or missing token",
            )
        }
        return null
    }

    override fun serve(session: IHTTPSession): Response {
        var uri = session.uri
        if (!requestPolicy.allowsHost(session.headers)) {
            return webError(Response.Status.FORBIDDEN, "Host is not allowed")
        }
        if (session.method == Method.OPTIONS) {
            return webError(Response.Status.FORBIDDEN, "Cross-origin access is disabled")
        }
        if (uri == "/pair") return servePairing(session)
        if (session.method == Method.GET && uri in browserEntries &&
            AppConfig.webServiceAuthEnabled && !pairing.isAuthorized(session, AppConfig.webServiceToken)
        ) {
            return redirect("/pair")
        }
        val isApiRequest = session.method == Method.POST || isApiRequest(uri)
        if (isApiRequest) {
            if (!requestPolicy.allowsBrowserRequest(session.headers)) {
                return webError(Response.Status.FORBIDDEN, "Origin is not allowed")
            }
            checkAuth(session)?.let { return it }
            val isPost = session.method == Method.POST
            if ((isPost || uri in directoryRoutes) &&
                !requestPolicy.allowsMutation(session.headers, allowJsonBody = isPost)
            ) {
                return webError(Response.Status.FORBIDDEN, "Mutation requires a trusted request")
            }
        }
        WebService.serve()
        var returnData: ReturnData? = null
        //必须保留完整头（含boundary）：用contentType重写会剥掉boundary，multipart解析必然失败
        val ct = ContentType(session.headers["content-type"]).tryUTF8()
        session.headers["content-type"] = ct.contentTypeHeader
        val startAt = System.currentTimeMillis()

        try {
            when (session.method) {
                Method.POST -> {
                    val limit = if (uri == "/addLocalBook") MAX_UPLOAD_BYTES else MAX_JSON_BYTES
                    WebRequestPolicy.postBodyError(session.headers, limit)?.let { status ->
                        return webError(status, "Invalid or oversized request body")
                    }
                    val files = HashMap<String, String>()
                    val postData = if (uri == "/addLocalBook") {
                        if (!ct.isMultipart) {
                            return webError(Response.Status.UNSUPPORTED_MEDIA_TYPE, "Expected multipart upload")
                        }
                        session.parseBody(files)
                        if (files.keys != setOf("fileData")) {
                            return webError(Response.Status.BAD_REQUEST, "Expected one book file")
                        }
                        null
                    } else {
                        val length = session.headers.getValue("content-length").toInt()
                        if (length == 0) null else {
                            val buffer = ByteArray(length)
                            DataInputStream(session.inputStream).readFully(buffer)
                            buffer.toString(Charsets.UTF_8)
                        }
                    }

                    returnData = runBlocking {
                        when (uri) {
                            "/saveBookSource" -> BookSourceController.saveSource(postData)
                            "/saveBookSources" -> BookSourceController.saveSources(postData)
                            "/deleteBookSources" -> BookSourceController.deleteSources(postData)
                            "/saveRssSource" -> RssSourceController.saveSource(postData)
                            "/saveRssSources" -> RssSourceController.saveSources(postData)
                            "/deleteRssSources" -> RssSourceController.deleteSources(postData)
                            "/saveBook" -> BookController.saveBook(postData, allowLocal = false)
                            "/deleteBook" -> BookController.deleteBook(postData)
                            "/saveBookProgress" -> BookController.saveBookProgress(postData)
                            "/addLocalBook" -> BookController.addLocalBook(session.parameters, files)
                            "/saveReadConfig" -> BookController.saveWebReadConfig(postData)
                            "/saveReplaceRule" -> ReplaceRuleController.saveRule(postData)
                            "/deleteReplaceRule" -> ReplaceRuleController.delete(postData)
                            "/testReplaceRule" -> ReplaceRuleController.testRule(postData)
                            else -> null
                        }
                    }
                }

                Method.GET -> {
                    val parameters = session.parameters

                    when (uri) {
                        //书架页按钮会以 /backup/ 带尾斜杠访问，两种写法都要命中备份接口
                        "/backup", "/backup/" -> {
                            val response = BackupController.backup()
                            response.addHeader("Cache-Control", "no-store")
                            return response
                        }
                    }

                    returnData = when (uri) {
                        "/getBookSource" -> BookSourceController.getSource(parameters)
                        "/getBookSources" -> BookSourceController.sources
                        "/getBookshelf" -> BookController.bookshelf
                        "/getChapterList" -> BookController.getChapterList(parameters)
                        "/refreshToc" -> BookController.refreshToc(parameters)
                        "/getBookContent" -> BookController.getBookContent(parameters)
                        "/cover" -> BookController.getWebCover(parameters)
                        "/image" -> BookController.getImg(parameters)
                        "/getReadConfig" -> BookController.getWebReadConfig()
                        "/getRssSource" -> RssSourceController.getSource(parameters)
                        "/getRssSources" -> RssSourceController.sources
                        "/getReplaceRules" -> ReplaceRuleController.allRules
                        "/backupPreview" -> BackupController.getBackupPreview()
                        else -> null
                    }
                }

                else -> return webError(Response.Status.METHOD_NOT_ALLOWED, "Method is not allowed")
            }

            if (returnData == null) {
                if (session.method != Method.GET || isApiRequest) {
                    return webError(Response.Status.NOT_FOUND, "Route is not available")
                }
                if (!uri.startsWith('/') || uri.split('/').any { it == "." || it == ".." } ||
                    uri.any { it == '\\' || it.isISOControl() }
                ) {
                    return webError(Response.Status.BAD_REQUEST, "Invalid asset path")
                }
                if (uri.endsWith("/"))
                    uri += "index.html"
                return assetsWeb.getResponse(uri).apply {
                    addHeader("Referrer-Policy", "same-origin")
                }
            }

            val response = if (returnData.data is Bitmap) {
                val outputStream = ByteArrayOutputStream()
                (returnData.data as Bitmap).compress(Bitmap.CompressFormat.PNG, 100, outputStream)
                val byteArray = outputStream.toByteArray()
                outputStream.close()
                val inputStream = ByteArrayInputStream(byteArray)
                newFixedLengthResponse(
                    Response.Status.OK,
                    "image/png",
                    inputStream,
                    byteArray.size.toLong()
                )
            } else {
                val data = returnData.data
                if (data is List<*> && data.size > ReadConstants.CHUNKED_RESPONSE_LIST_THRESHOLD) {
                    val pipe = Pipe(ReadConstants.PIPE_BUFFER_SIZE.toLong())
                    Coroutine.async {
                        pipe.sink.buffer().outputStream().bufferedWriter(Charsets.UTF_8).use {
                            GSON.toJson(returnData, it)
                        }
                    }
                    newChunkedResponse(
                        Response.Status.OK,
                        "application/json",
                        pipe.source.buffer().inputStream()
                    )
                } else {
                    newFixedLengthResponse(GSON.toJson(returnData))
                }
            }
            response.addHeader("Cache-Control", "no-store")
            LogUtils.d(TAG) {
                "${session.method.name} ${response.status.requestStatus} in ${System.currentTimeMillis() - startAt} ms"
            }
            return response
        } catch (_: FileNotFoundException) {
            return webError(Response.Status.NOT_FOUND, "File is not available")
        } catch (_: EOFException) {
            return webError(Response.Status.BAD_REQUEST, "Incomplete request body")
        } catch (_: ResponseException) {
            return webError(Response.Status.BAD_REQUEST, "Invalid request body")
        } catch (e: Exception) {
            LogUtils.d(TAG) {
                "${session.method.name} failed (${e.javaClass.simpleName})"
            }
            return webError(Response.Status.INTERNAL_ERROR, "Request failed")
        }

    }

    private fun servePairing(session: IHTTPSession): Response {
        if (session.method == Method.GET) return assetsWeb.getResponse("/pair.html").apply {
            addHeader("Cache-Control", "no-store")
            addHeader("Content-Security-Policy", "default-src 'none'; form-action 'self'; frame-ancestors 'none'")
        }
        if (session.method != Method.POST || !requestPolicy.allowsMutation(session.headers)) {
            return webError(Response.Status.FORBIDDEN, "Pairing request is not allowed")
        }
        WebRequestPolicy.postBodyError(session.headers, MAX_PAIR_BODY_BYTES)?.let {
            return webError(it, "Invalid pairing request")
        }
        if (!AppConfig.webServiceAuthEnabled) return redirect("/")

        val body = ByteArray(session.headers.getValue("content-length").toInt())
        val entered = try {
            DataInputStream(session.inputStream).readFully(body)
            val fields = body.toString(Charsets.UTF_8)
            if (!fields.startsWith("token=") || '&' in fields) {
                return webError(Response.Status.BAD_REQUEST, "Invalid pairing request")
            }
            URLDecoder.decode(fields.substringAfter('='), "UTF-8")
        } catch (_: EOFException) {
            return webError(Response.Status.BAD_REQUEST, "Incomplete pairing request")
        } catch (_: IllegalArgumentException) {
            return webError(Response.Status.BAD_REQUEST, "Invalid pairing request")
        }
        val token = AppConfig.webServiceToken
        if (!WebRequestPolicy.isAuthorized(token, emptyMap(), entered)) {
            return webError(Response.Status.UNAUTHORIZED, "Unauthorized: invalid or missing token")
        }
        return redirect("/").apply {
            val cookie = pairing.credential(token)
            addHeader("Set-Cookie", "${WebPairing.COOKIE}=$cookie; Path=/; HttpOnly; SameSite=Strict")
        }
    }

    private fun redirect(location: String): Response =
        newFixedLengthResponse(Response.Status.REDIRECT_SEE_OTHER, MIME_PLAINTEXT, "").apply {
            addHeader("Location", location)
            addHeader("Cache-Control", "no-store")
            closeConnection(true)
        }

    companion object {
        private const val TAG = "AppTag.HttpServer"
        private const val MAX_JSON_BYTES = 8L * 1024 * 1024
        private const val MAX_UPLOAD_BYTES = 64L * 1024 * 1024
        private const val MAX_PAIR_BODY_BYTES = 4L * 1024
        private val directoryRoutes = setOf("/getChapterList", "/refreshToc")
        private val browserEntries = setOf(
            "/", "/index.html",
            "/vue/", "/vue/index.html", "/uploadBook/", "/uploadBook/index.html",
        )
    }

}
