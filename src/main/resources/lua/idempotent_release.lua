-- 安全释放防重 Key：只有当 Redis 里存的 Value 等于当前请求 Token 时才删除，防止误删其他请求的锁
if redis.call('GET', KEYS[1]) == ARGV[1] then
    return redis.call('DEL', KEYS[1])
else
    return 0
end
