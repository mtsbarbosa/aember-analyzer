package com.aember.analyzer.adapter.rest

import com.aember.analyzer.application.PositionRecordRequest
import com.aember.analyzer.application.PositionService
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

data class PositionScreenRequest(val ai: List<String>, val base: String = "tactical")

/** Stored positions for screening AI changes (see [PositionService]); both calls block until done. */
@RestController
@RequestMapping("/api/positions")
class PositionController(private val positions: PositionService) {

    @PostMapping("/record")
    fun record(@RequestBody request: PositionRecordRequest) = positions.record(request)

    @PostMapping("/{name}/screen")
    fun screen(@PathVariable name: String, @RequestBody request: PositionScreenRequest) =
        positions.screen(name, request.ai, request.base)
}
