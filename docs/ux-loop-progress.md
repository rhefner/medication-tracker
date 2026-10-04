# UX hardening loop — progress ledger

Loop: review panel (3 lenses) → consolidate top-5 → fix → build/test → verify → commit → release.
Branch: `ux-hardening`. Base: v1.4.0 (versionCode 5, commit a5758c1).

## Iteration log

| # | Date | Reviewers' top findings | Fixed | Version | Verified |
|---|------|------------------------|-------|---------|----------|
| 1 | 2026-10-03 | A: alarm silenced by backgrounding (crit), snooze/log dedup (high), 31d history truncation (high), undo drains stock (high), interval re-anchor on edit (med) · B: unguarded delete (crit), missed doses vanish + dishonest adherence (crit), no action feedback + fake chip (high), editor blank-load + save below fold (high), color-only adherence dots (med) | alarm re-fire+30min expiry, delete confirm dialogs, MISSED state on Today, snooze guard + pre-insert dedup, snackbar feedback w/ undo, undo restores stock (deferred: history>31d, interval anchor, refill notification, editor loading state, calendar semantics) | 1.5.0-ux1 (vc6) | ✅ build+20/20 tests, committed ba7853b |

Reviewer C failed (audited wrong repo — NAS reorg artifacts); discarded. Lenses A+B provided 10 findings.

| 2 | 2026-10-04 | B2: silent actions on Calendar/History (high, undo re-increments stock silently), silent delete result (med), refill cards dead ends (med), History ignores 12/24h clock (med), dead Archived AssistChip (med) | snackbars+undo on Calendar & History, delete feedback in Meds, refill tap-to-edit, TimeFmt in History, shared StatusBadge, interval anchor preserved on edit (parity reviewer hallucinated again — discarded) | 1.6.0-ux2 (vc7) | ✅ build+20/20 tests verified by parent, commit 622b0ec, APK sha 731d4bf8… |

| 3 | 2026-10-04 | Structural (promoted from iter-1 deferrals): history truncated at 31/100 days; refill threshold never notifies (passive banner only) | History/Home observe all logs (percent still 30d per Pillo metric), Calendar 365d, new AdherenceTest proves 45-day windows; pillо_refills notification channel + crossing-only showRefill on stock decrement | 1.7.0-ux3 (vc8) | ✅ build+21/21 tests verified by parent, commit 453d18b, APK sha 3d614db5… |

| 4 | 2026-10-04 | iter3 reliability review (VALID, guardrails worked): alarm chain dies silently on exception (high), no TIMEZONE_CHANGED rearm + exact-millis staleness check drops DST slots (high), custom sound ignored on notify path (med-high), PRN double-tap drains stock (med), delete/disable leaves armed alarms + pinned notification (med) | next-armed-before-notify + safety re-arm + 24h chain keeper, TIMEZONE_CHANGED/TIME_SET rearm + ±2h tolerance, per-notification sound + versioned channels, domain/PrnDedup 60s window + 4 tests, AlarmScheduler.cancel on delete/disable | 1.8.0-ux4 (vc9) | ✅ build+25/25 tests verified by parent, commit 08bbe1f, APK sha 33f81586… |

| 5 | 2026-10-04 | iter5 UX review (VALID): editor blank-load flash (med), nav bar overlaps editor via route-match bug + Save below fold (high), ambiguous weekday header + color-only calendar dots (med), snooze chips clip on narrow screens (med), whole-row cards wrap action buttons (med) | editor CircularProgressIndicator, showBar=!route.startsWith("edit") + imePadding, locale DayOfWeek header + filled/hollow dot shapes + TalkBack semantics, snooze Row horizontalScroll + 48dp chips, explicit Edit IconButtons on dose/PRN rows (fixer died on tokens; parent finished B4/B5 + version) | 1.9.0-ux5 (vc10) | ✅ build+25/25 tests verified by parent, commit 8ee0ea3, APK sha d225851d… |
