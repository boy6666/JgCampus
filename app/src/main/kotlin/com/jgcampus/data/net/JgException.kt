/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.data.net

import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * 教务业务异常：
 * - [authFailed]：账号/密码/验证码错误，需要用户重新输入凭据
 * - [sessionExpired]：会话失效，需要重新登录
 */
class JgException(
    message: String,
    val authFailed: Boolean = false,
    val sessionExpired: Boolean = false,
) : Exception(message)

/** 纯网络类错误（断网/DNS/超时），区别于教务业务错误。 */
fun isNetworkError(e: Throwable): Boolean = when (e) {
    is UnknownHostException, is SocketTimeoutException, is IOException -> true
    else -> e.cause?.let { isNetworkError(it) } == true
}
