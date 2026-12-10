package com.example.myapplication

fun showDownloadStatus(status: String) {
    println("Download status: $status")
// $status = string interpolation
// It inserts a variable's value into a string
}

fun main() {

    showDownloadStatus("Waiting")

    showDownloadStatus("Downloading")

    showDownloadStatus("Complete")

}