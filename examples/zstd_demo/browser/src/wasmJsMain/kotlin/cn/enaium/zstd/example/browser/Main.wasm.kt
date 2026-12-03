package cn.enaium.zstd.example.browser

import cn.enaium.zstd.example.demoReport
import kotlinx.browser.document
import org.w3c.dom.HTMLElement

fun main() {
    val output = document.getElementById("output") as? HTMLElement
    output?.textContent = demoReport()
}
