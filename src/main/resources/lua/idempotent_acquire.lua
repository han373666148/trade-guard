-- 原子判重并占位：Key 不存在则写入 Value 并设置过期时间(秒)返回 1；已存在返回 0
if redis.call('SET', KEYS[1], ARGV[1], 'NX', 'EX', tonumber(ARGV[2])) then
    return 1
else
    return 0
end
