package com.example.kttask.Modelclass

data class LocationModel(
    val time: String,
    val address: String,
    val latitude: Double,
    val longitude: Double,
    val id: Long = 0
)
