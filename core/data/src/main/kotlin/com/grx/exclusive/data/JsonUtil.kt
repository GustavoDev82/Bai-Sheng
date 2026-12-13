package com.grx.exclusive.data

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

/**
 * Utilitário de serialização JSON baseado em Gson.
 * Substitui a construção manual de JSON via org.json.*
 */
object JsonUtil {

    @PublishedApi internal val gson = Gson()

    /**
     * Serializa um objeto para JSON string.
     */
    fun toJson(obj: Any): String = gson.toJson(obj)

    /**
     * Desserializa uma string JSON para o tipo especificado.
     */
    inline fun <reified T> fromJson(json: String): T = gson.fromJson(json, T::class.java)

    /**
     * Desserializa uma string JSON para um tipo genérico (ex: List<Type>).
     */
    fun <T> fromJson(json: String, type: TypeToken<T>): T = gson.fromJson(json, type.type)

    /**
     * Verifica se uma string é JSON válido.
     */
    fun isValidJson(json: String): Boolean = try {
        gson.fromJson(json, Any::class.java) != null
        true
    } catch (_: Exception) {
        false
    }
}
