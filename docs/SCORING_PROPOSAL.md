# Scoring: review of SCORING_SPEC_DRAFT.md and proposed values

Status: **proposal, not implemented.** Waiting for answers to the open questions at the bottom.

## What is already solid
- The repetition table is exactly right: R(n) = 0.95^(min(n,5)^1.7) gives 100, 95, 84.65, 71.75, 58.19, 45.33 % (checked).
- Positive scores always being positive, attempts being per unique puzzle, and hints/mistakes/time only affecting solved games are all consistent and implementable.

## Gaps to close (and how I would close them)
1. **Floor.** D + T - H - M can go negative with many hints/mistakes. Proposal: base = max(0.10 x D, D + T - H - M), so a solve is always positive.
2. **Scale.** Express T, H, M as fractions of D so they are comparable: S+ = D x max(0.10, 1 + t - h - m) x R(n), with t <= 0.50.
3. **Time (T).** Needs a par time P per puzzle class. T = 0.5 x D x clamp((2 - r) / 1.5, 0, 1) with r = playTime / P (full bonus at <= 0.5 x par, none at >= 2 x par). Default par (minutes) = cells x k x m x 1.25^variants, k = 0.10 (Sudoku) or 0.14 (Akari), m = 1 / 1.8 / 3 for Easy / Medium / Hard. Examples: Sudoku 9x9 = 8.1 / 14.6 / 24.3 min; Akari 10x10 Medium = 25.2 min. Placeholders; after >= 5 solves in a class, blend toward the player's own median.
4. **Hint weights (fractions of D).** progress check 0.05, cell highlight 0.10, technique 0.12, reveal / fix 0.20, unrecorded hints 0.12. Caps: hints <= 0.70, mistakes <= 0.60. Average hint about 0.12 vs mistake 0.10 ("slightly greater").
5. **Mistake definition.** A fill move that no valid solution contains (single-entry test, same as the wrong-cell hint). Counted from the move log after the game, each wrong fill once (even if later corrected). Erasing, pencil marks and dots are never mistakes. Games without a move log cannot be scored for mistakes.
6. **Which D.** Use the *actual* technique grade, not the requested difficulty (they can differ). Puzzles with several / unlimited solutions have no grade: see question 3.
7. **Size / farming hole.** D alone rewards a 4x4 Easy (about 1.5 min) the same as a 14x14 Easy, so small boards would out-earn hard boards per hour. Proposal: class factor C (Sudoku 4x4 0.35, 6x6 0.65, 9x9 1.0; Akari 5x5 0.35, 7x7 0.6, 10x10 1.0, 14x14 1.5; +10 % per Sudoku variant) multiplying S+ and S-. See question 1.
8. **Negative side.** With random seeds almost every puzzle is "new", so the 60 % first-attempt discount applies to almost every abandonment, which makes cherry-picking (generate, look, give up) cheap. See question 2. Also the draft says solves restore the penalty multiplier by X % *and* that failure history persists: these conflict if both X are equal. Proposal: failures reduce P_i by 10 points, solves restore 5 points, minimum 50 %, so history persists.
9. **"Failed" vs "Abandoned".** The app has one unsolved outcome (Give up, Restart, New game all mark abandoned). Proposal: treat all as "Unsolved" with the same value (-1 x D x P_i x U(n)); keep the two names in the doc for future lives / time-limit modes.
10. **Grace.** Proposal: no penalty if a game is abandoned within 30 s and 3 moves (accidental start), at most 3 times per day. Otherwise cherry-picking becomes free.
11. **Storage.** Save the components per finished game (D, C, P, t, H, M, R, P_i, U, formula version) in a `score_event` table, store scores as integers (points x 100), and let "recalculate" re-derive them when the formula changes.

## Worked examples (proposed values, C = 1)
| Case | Score |
|---|---|
| Easy, on par, clean | 1.33 |
| Easy, twice as fast, clean | 1.50 |
| Medium, on par, check + reveal hint, 1 mistake | 1.97 |
| Hard, 2.5 x par, 3 mistakes | 2.10 |
| Hard, on par, 5 hints, 6 mistakes (floored) | 0.40 |
| Medium, clean, third replay of the same puzzle (R = 71.75 %) | 2.26 |
