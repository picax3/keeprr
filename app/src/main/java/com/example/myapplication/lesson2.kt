package com.example.myapplication

fun main() {

// Application name
    val appName: String = "keeprr"
/* val appName — declares the variable
: String — specifies its data type
= "keeprr" — assigns its value.
val appName = "keeprr"
This is called type inference */

// Download progress percentage
    var downloadProgress: Int = 0
// Download speed in MB/s
    var downloadSpeed: Double = 2.5
// Is the download complete?
    var downloadComplete: Boolean = false
// Update progress
// Number of downloads
    var downloadCount: Int = 0
// Application version
    val appVersion: String = "1.0"
// Is keeprr ready?
    val appReady: Boolean = true

    println(appName)
    println(downloadProgress)
    println(downloadSpeed)
    println(downloadCount)
    println(appVersion)
    println(appReady)

}

fun sayHello() {
    println("Welcome to keeprr!")
/* fun — tells Kotlin you're creating a function
 sayHello — the function's name
 () — where parameters go
 { } — contains the code the function executes.*/
}