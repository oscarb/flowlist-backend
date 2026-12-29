-- Counts a request in one or more fixed windows, unless any of them is full.
-- Redis runs a script without other commands in between, so simultaneous requests can't all pass.
--
-- KEYS: one counter per window
-- ARGV: limit and length in seconds for each window, in the same order as KEYS
-- Returns 0 if the request was counted, otherwise the seconds until it's allowed again

local wait = 0
for i, key in ipairs(KEYS) do
    local limit = tonumber(ARGV[2 * i - 1])
    -- GET gives false for a missing key
    local count = tonumber(redis.call('GET', key) or 0)
    if count >= limit then
        -- Rounded up, so that nobody is told to come back too early
        wait = math.max(wait, math.ceil(redis.call('PTTL', key) / 1000), 1)
    end
end

-- A blocked request isn't counted in any window: retrying in a full hour must not use up the day
if wait > 0 then
    return wait
end

for i, key in ipairs(KEYS) do
    redis.call('INCR', key)
    -- NX: only the first request starts the window, later ones don't extend it
    redis.call('EXPIRE', key, ARGV[2 * i], 'NX')
end
return 0
