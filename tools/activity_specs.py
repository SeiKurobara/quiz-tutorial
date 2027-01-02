"""Reviewed Phase 15 assignments. Oracles enumerate seats, deals and equal groups."""


def groups(rows, seats):
    totals = [len([(r, s) for r in range(count) for s in range(seats)]) for count in (rows, rows+1)]
    return tuple(map(str, totals))


def share(cards, people):
    hands = [[] for _ in range(people)]
    pile = list(range(cards))
    while len(pile) >= people:
        for hand in hands:
            hand.append(pile.pop())
    return str(len(hands[0])), str(len(pile))


def reduce_pair(a, b):
    for groups in range(min(a, b), 0, -1):
        if a % groups == b % groups == 0:
            top, bottom = len(range(0, a, groups)), len(range(0, b, groups))
            return str(top) if bottom == 1 else f"{top}/{bottom}"
    raise ValueError("Expected positive counts")


def ratios(red, blue):
    tiles = ["red"]*red + ["blue"]*blue
    return reduce_pair(red, blue), reduce_pair(red, len(tiles))


def rates(pages, minutes):
    return reduce_pair(pages, minutes), reduce_pair(minutes, pages)


def assignments(grid):
    def activity(fn, title, instruction, controls, labels, start):
        return dict(id="math-"+fn.__name__, title=title, instruction=instruction,
                    controls=controls, labels=labels, start=start, answers={p: fn(*p) for p in grid})
    return [
        activity(groups, "Add a row of seats",
                 "Predict how many seats one more full row adds. Change the row length and compare the totals.",
                 ["Rows", "Seats per row"], ["Seats now", "Seats with one extra row"], [3, 4]),
        activity(share, "Deal whole cards",
                 "Give everyone one card per round. Stop when there are too few for another round. Can you make the leftover count zero?",
                 ["Cards", "People"], ["Cards per person", "Cards left over"], [13, 3]),
        activity(ratios, "Which tiles count?",
                 "Compare red tiles with blue tiles, then with all tiles. Try equal counts. Why does only the first comparison give 1?",
                 ["Red tiles", "Blue tiles"], ["Red to blue", "Red to all"], [6, 9]),
        activity(rates, "Reverse a reading rate",
                 "Keep the minutes fixed and increase the pages. Which average goes down? Fractions show exact values.",
                 ["Pages", "Minutes"], ["Pages per minute", "Minutes per page"], [15, 6]),
    ]
