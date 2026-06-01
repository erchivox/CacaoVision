package com.trino.cacaovision.db

data class Proveedor(
    val id: Long = 0,
    val nombre: String,
    val contacto: String = "",
    val fechaRegistro: String = ""
)

data class MuestraCacao(
    val id: Long = 0,
    val idProveedor: Long,
    val tipoCacao: String,   // "superficial" | "corte"
    val pesoKg: Float,
    val fecha: String = ""
)

data class ResultadoIA(
    val id: Long = 0,
    val idRegistro: Long,
    val porcentajePrimera:  Float = 0f,
    val porcentajeSegunda:  Float = 0f,
    val porcentajeMoho:     Float = 0f,
    val porcentajeInsectos: Float = 0f,
    val calidadFinal:       Float = 0f,
    val imgExternaPath:     String? = null,
    val imgCortePath:       String? = null
)

/** Vista plana para mostrar en el historial (JOIN de las 3 tablas) */
data class HistorialItem(
    val idResultado:        Long,
    val idRegistro:         Long,
    val nombreProveedor:    String,
    val tipoCacao:          String,
    val pesoKg:             Float,
    val fecha:              String,
    val porcentajePrimera:  Float,
    val porcentajeSegunda:  Float,
    val porcentajeMoho:     Float,
    val porcentajeInsectos: Float,
    val calidadFinal:       Float,
    val imgExternaPath:     String?,
    val imgCortePath:       String?
)