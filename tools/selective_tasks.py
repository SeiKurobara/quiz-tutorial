"""Phase 10 contracts and independent finite-domain oracles."""
from decimal import Decimal, ROUND_HALF_UP


PUBLIC = ((0, 3), (1, 2), (3, 8), (5, 5), (8, 3), (11, 4), (17, 6), (29, 12), (37, 7))
TASKS = {
    "mean": "Two study sessions lasted x and y minutes. Round their mean to whole minutes.",
    "tenths": "Share x litres equally among y containers. Return the rounded number of tenths of a litre per container.",
    "remaining": "An x-minute lesson has y minutes completed. Round remaining minutes to the nearest five-minute block, returning the number of blocks. Never negative.",
    "centres": "Distribute x points across y learners as evenly as possible. Return the rounded average plus a fixed 3 points.",
    "quarter": "Study for x minutes on each of y days. Round total minutes to the nearest quarter hour, returning the number of quarter hours.",
    "trim": "Drop y cards from each end of a deck of x cards. Return the remaining count, zero if the drops overlap.",
    "gap": "Two number-line markers sit at x and y. Return the nonnegative distance between them.",
    "shift": "On a ring of y cards, advance x positions from zero and then two more. Return the zero-based index.",
    "bookend": "Each of y modules has x lessons. Add one warmup and one review per module. Return total activities.",
    "streak": "Every third day of an x-day streak awards y points. Return points earned only on those days.",
    "overflow": "Up to y learners fit at each of three tables. Return how many of x learners lack a seat.",
    "duos": "Form pairs separately in two classes of x and y learners. Return the combined number of complete pairs.",
    "split": "Divide x flashcards as evenly as possible among y learners. Return how many learners receive the lower share, or y when shares are equal.",
    "distance": "Locate x between consecutive multiples of y. Return its distance to the nearer multiple, zero on a multiple.",
    "pause": "Insert a two-minute break between consecutive y-minute study blocks within x minutes of study. Include a final partial block. Return break minutes only.",
    "stride": "Visit indices 0, 3, 6 and so on in a list of x entries, stopping after y visits. Return the number visited.",
    "mirror": "A cursor bounces from 0 to y and back forever. After x unit moves from 0, return its position.",
    "sheets": "Each sheet holds 2 rows of y labels. How many sheets are needed for x labels, including a partially filled sheet?",
    "thirds": "Share x items among y people as evenly as possible. Return how many complete groups of three fit in the largest share.",
    "refund": "A course costs x credits. Apply a discount of y percent, rounded to whole credits before subtracting it. Return final cost.",
}


def nearest(n, d):
    return int((Decimal(n)/d).to_integral_value(rounding=ROUND_HALF_UP))


def reference(name, x, y):
    if name == "mean":
        return nearest(sum([x, y]), 2)
    if name == "tenths":
        return nearest(x*10, y)
    if name == "remaining":
        return nearest(len(range(y, x)), 5)
    if name == "centres":
        return nearest(x, y)+3
    if name == "quarter":
        return nearest(sum([x]*y), 15)
    if name == "trim":
        return len(list(range(x))[y:][:-y])
    if name == "gap":
        return abs(x-y)
    if name == "shift":
        return (list(range(y))*43)[x+2]
    if name == "bookend":
        return sum(1+x+1 for _ in range(y))
    if name == "streak":
        return sum(y for _ in range(3, x+1, 3))
    if name == "overflow":
        return len(list(range(x))[3*y:])
    if name == "duos":
        return sum(len(list(zip(range(0, n, 2), range(1, n, 2)))) for n in (x, y))
    if name in ("split", "thirds"):
        shares = [0]*y
        for i in range(x):
            shares[i % y] += 1
        return shares.count(min(shares)) if name == "split" else len(range(3, max(shares)+1, 3))
    if name == "distance":
        return min(abs(x-m) for m in range(0, x+y+1, y))
    if name == "pause":
        return sum(2 for _ in range(y, x, y))
    if name == "stride":
        return len(range(0, x, 3)[:y])
    if name == "mirror":
        position, direction = 0, 1
        for _ in range(x):
            position += direction
            if position in (0, y):
                direction *= -1
        return position
    if name == "sheets":
        return len(range(0, x, 2*y))
    if name == "refund":
        return x-nearest(x*y, 100)
    raise ValueError(name)


def partition(name):
    public = [(x, y, reference(name, x, y)) for x, y in PUBLIC]
    boundary, hidden = [], []
    for y in range(1, 17):
        edges = {0, 1, 39, 40}
        for pivot in (y//2, y, 2*y, 3*y):
            edges.update((pivot-1, pivot, pivot+1))
        for x in range(41):
            if (x, y) not in PUBLIC:
                (boundary if x in edges else hidden).append((x, y, reference(name, x, y)))
    return public, boundary, hidden
