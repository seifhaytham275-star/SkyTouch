class RateLimiter:
    def __init__(self, max_steps: int = 20):
        self.max_steps = max(1, min(int(max_steps), 20))
        self.steps = 0
        self.last_hash = None
        self.stuck = 0
    def tick(self) -> bool:
        self.steps += 1
        return self.steps <= self.max_steps
    def observe(self, screen_hash: str) -> bool:
        self.stuck = self.stuck + 1 if screen_hash == self.last_hash else 0
        self.last_hash = screen_hash
        return self.stuck < 2
