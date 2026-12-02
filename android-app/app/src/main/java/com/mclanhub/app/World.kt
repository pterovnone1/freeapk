package com.mclanhub.app

data class World(
    val name: String,
    val address: String,
    val port: Int
) {
    val endpoint: String
        get() = "$address:$port"
}
