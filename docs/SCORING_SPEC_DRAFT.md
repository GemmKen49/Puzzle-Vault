# Puzzle Comparison Scoring System

## 1. Difficulty Values

| Difficulty | Base Value |
|---|---:|
| Easy | 1 |
| Medium | 2 |
| Hard | 3 |

Harder puzzles offer greater scoring potential but also carry greater negative consequences.

## 2. Positive Scoring — Solved Puzzles

Formula:

$$
S_+=(D+T-H-M)\times R(n)
$$

| Variable | Meaning |
|---|---|
| D | Puzzle difficulty |
| T | Time bonus |
| H | Hint penalty |
| M | Mistake penalty |
| R(n) | Repetition multiplier |

Established decisions:
- Solving always produces a positive score.
- Hints carry a slightly greater penalty than mistakes.
- Faster solving increases the score.
- Repeated successful completions reduce the reward.

## 3. Repetition Formula

$$
R(n)=0.95^{(\min(n,5)^{1.7})}
$$

The counter starts at zero for the first solve.

| Repetition Count | Reward Multiplier |
|---:|---:|
| 0 (First solve) | 100% |
| 1 | 95% |
| 2 | 84.65% |
| 3 | 71.75% |
| 4 | 58.19% |
| 5+ | 45.33% |

Rules:
- Repetition only reduces positive rewards.
- Repetition never reduces negative penalties.
- The multiplier stops decreasing after the fifth repetition.

## 4. Negative Scoring — Failed and Abandoned Puzzles

Formula:

$$
S_-=-D\times P_i\times U(n)
$$

| Variable | Meaning |
|---|---|
| D | Puzzle difficulty |
| P_i | Puzzle-specific PPS multiplier |
| U(n) | Unique-attempt multiplier |

Established decisions:
- Abandonment and failure both use an outcome multiplier of -1.
- Neither earns positive points.
- Repetition does not reduce their penalties.
- Hints, mistakes and solving time do not reduce negative penalties.

## 5. Unique-Attempt Adjustment

New puzzles receive reduced penalties to encourage exploration.

| Attempt | Penalty Multiplier | Penalty Reduction |
|---:|---:|---:|
| First | 40% | 60% |
| Second | 60% | 40% |
| Third | 80% | 20% |
| Fourth onwards | 100% | 0% |

Rules:
- Applies only to negative outcomes.
- Each unique puzzle has its own attempt progression.
- Previous outcomes do not change the attempt progression.

## 6. Pitiful Penalty System (PPS)

PPS gradually reduces negative penalties through repeated failures and abandonments.

Rules:
- Each failure or abandonment reduces the penalty multiplier by X%.
- Each successful solve restores it by X%.
- The multiplier cannot exceed its original 100%.
- The multiplier has a predefined minimum.
- Previous failure history persists even after successful solves.
- PPS belongs to an individual unique puzzle, not the player globally.
- Different puzzles maintain independent PPS histories.

Purpose:
- Prevents repeated failures from becoming permanently punishing.
- Prevents players from transferring accumulated pity between puzzles.
- Allows recovery without completely forgiving repeated failures.

## 7. Remaining Values to Determine

| Component | Status |
|---|---|
| Difficulty values | Established |
| Repetition formula | Established |
| Unique-attempt curve | Established |
| Separate positive/negative formulas | Established |
| Puzzle-specific PPS | Established |
| Time weighting | Undecided |
| Hint penalty | Undecided |
| Mistake penalty | Undecided |
| PPS reduction per failure | Undecided |
| PPS recovery per solve | Undecided |
| PPS minimum | Undecided |

## 8. Overall Design Philosophy

The system aims to:
- Reward successful and efficient puzzle-solving.
- Reward accuracy and independent problem-solving.
- Make harder puzzles more worthwhile.
- Discourage cherry-picking.
- Discourage repetitive score farming.
- Encourage exploration of unfamiliar puzzles.
- Make abandonment and failure meaningful.
- Allow recovery from repeated failures without permanently forgiving them.

**Central principle:** Player (me) should be rewarded for solving challenges well, encouraged to explore, and discouraged from exploiting the scoring system, without making failure an irreversible punishment.
