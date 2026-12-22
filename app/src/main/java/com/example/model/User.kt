package com.example.model

data class User(
    val id: String,
    val username: String,
    val password: String,
    val fullName: String,
    val city: String = "İzmir"
)
