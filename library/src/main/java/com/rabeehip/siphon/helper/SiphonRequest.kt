package com.rabeehip.siphon.helper

class SiphonRequest {
    private val urls: List<String>
    private val options = SiphonOptions()
    private val customCommandList: MutableList<String> = ArrayList()

    constructor(url: String) {
        urls = listOf(url)
    }

    constructor(urls: List<String>) {
        this.urls = urls
    }

    fun addOption(option: String, argument: String): SiphonRequest {
        options.addOption(option, argument)
        return this
    }

    fun addOption(option: String, argument: Number): SiphonRequest {
        options.addOption(option, argument)
        return this
    }

    fun addOption(option: String): SiphonRequest {
        options.addOption(option)
        return this
    }

    fun addCommands(commands: List<String>): SiphonRequest {
        customCommandList.addAll(commands)
        return this
    }

    fun getOption(option: String): String? {
        return options.getArgument(option)
    }

    fun getArguments(option: String): List<String?>? {
        return options.getArguments(option)
    }

    fun hasOption(option: String): Boolean {
        return options.hasOption(option)
    }

    fun buildCommand(): List<String> {
        val commandList: MutableList<String> = ArrayList()
        commandList.addAll(options.buildOptions())
        commandList.addAll(customCommandList)
        commandList.addAll(urls)
        return commandList
    }
}