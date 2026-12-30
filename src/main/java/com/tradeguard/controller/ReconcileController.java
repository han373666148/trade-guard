package com.tradeguard.controller;

import com.tradeguard.common.Result;
import com.tradeguard.entity.ReconcileDiff;
import com.tradeguard.service.ReconcileService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/reconcile")
@RequiredArgsConstructor
public class ReconcileController {

    private final ReconcileService reconcileService;

    @PostMapping("/run")
    public Result<Integer> run(
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        LocalDate targetDate = date != null ? date : LocalDate.now();
        return Result.ok(reconcileService.reconcile(targetDate));
    }

    @GetMapping("/diffs")
    public Result<List<ReconcileDiff>> listDiffs(
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) Integer status) {
        return Result.ok(reconcileService.listDiffs(date, status));
    }

    @PostMapping("/diffs/{id}/fix")
    public Result<ReconcileDiff> fixDiff(@PathVariable Long id) {
        return Result.ok(reconcileService.fixDiff(id));
    }
}
