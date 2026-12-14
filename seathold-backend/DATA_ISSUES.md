# DATA_ISSUES.md — `seats.json` Audit & Fixes

1. **Duplicate Case-Insensitive ID (`a3` vs `A3`):** Row A contains both `"A3"` and `"a3"`. Normalized IDs to uppercase and deduplicated by keeping the first valid entry.
2. **Currency Symbol & String Price (`"₹550"`):** Seat `A2` has `"price": "₹550"`. Stripped non-numeric characters and parsed as `550`.
3. **Negative Price (`-500`):** Seat `A5` has `"price": -500`. Rejected negative price and fell back to Row A's `basePrice` (`500`).
4. **String `basePrice` (`"400"`):** Row B defines `"basePrice": "400"`. Parsed numeric string to integer `400`.
5. **String Seat Number (`"4"`):** Seat `B4` has `"seat": "4"`. Parsed to integer `4`.
6. **Unsupported Status (`"BROKEN"`):** Seat `B6` has `"status": "BROKEN"`. Marked as `BOOKED` (unavailable) so it cannot be sold.
7. **Misplaced Seat & Lowercase Status (`C2` inside Row B, `"sold"`):** Row B's 8th entry is `"id": "C2", "seat": 2, "status": "sold"`. Ignored `C2` in Row B, synthesized missing seat `B8` as `AVAILABLE`, and normalized `"sold"` to `BOOKED`.
8. **Duplicate Seat Entry (`C4`):** Row C lists `C4` twice. Deduplicated by `(row, seatNumber)` keeping the first valid entry.
9. **Expired Hold in Seed Data (`C5`):** Seat `C5` has `"status": "HOLD"` with `"holdExpiresAt": "2025-11-30T20:05:00+05:30"` in the past. Initialized `C5` as `AVAILABLE`.
10. **Price in Paise (`basePricePaise: 20000`):** Row D uses `basePricePaise`. Converted to rupees (`20000 / 100 = 200`).
11. **Hyphenated ID (`"D-1"`):** Seat 1 in Row D has `"id": "D-1"`. Normalized ID to `D1`.
12. **Whitespace in ID (`" D3 "`):** Seat 3 in Row D has leading/trailing whitespace. Trimmed and normalized to `D3`.
13. **Null ID (`null`):** Seat 6 in Row D has `"id": null`. Reconstructed ID as `D6`.
14. **Out-of-Bounds Seat (`D9`):** Row D specifies `"seatCount": 8` but includes `D9`. Ignored seats outside `1..8`.
15. **Invalid Extra Row (`Row E`):** Specification defines 4 rows (`A` to `D`) with 8 seats each (32 seats). Excluded `Row E`.
