package com.xiaoxin.youyu.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.xiaoxin.youyu.common.ErrorCode;
import com.xiaoxin.youyu.constant.RedisConstant;
import com.xiaoxin.youyu.constant.UserConstant;
import com.xiaoxin.youyu.exception.BusinessException;
import com.xiaoxin.youyu.mapper.UserMapper;
import com.xiaoxin.youyu.model.domain.User;
import com.xiaoxin.youyu.service.UserService;
import com.xiaoxin.youyu.utils.AlgorithmUtils;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.math3.util.Pair;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.DigestUtils;
import org.springframework.util.StopWatch;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static com.xiaoxin.youyu.constant.UserConstant.USER_LOGIN_STATE;

/**
 * 用户服务实现类(星球编码改成验证码)
 *
 * @author xiaoxin
 */
@Service
@Slf4j
public class UserServiceImpl extends ServiceImpl<UserMapper,User> implements UserService{
    /**
     * 正则表达式，不包含特殊字符
     */
    private static final String validPattern = "[`~!@#$%^&*()+=|{}':;',\\\\[\\\\].<>/?~！@#￥%……&*（）——+|{}【】‘；：”“’。，、？]";

    /**
     * 预编译提升性能
     */
    private static final Pattern PATTERN = Pattern.compile(validPattern);
    /**
     * 盐值，混淆密码
     */
    private static final String SALT = "xiaoxinyyds";
    @Resource
    private UserMapper userMapper;
    @Resource
    private RedisTemplate<String,Object> redisTemplate;
    @Autowired
    private RedissonClient redissonClient;

    /**
     * @param safetyUser
     * @return
     */
    private static Map<String,Object> putUserHash(User safetyUser){
        Map<String,Object> map = new HashMap<>();
        map.put("id", safetyUser.getId());
        map.put("username", safetyUser.getUsername());
        map.put("userAccount", safetyUser.getUserAccount());
        map.put("avatarUrl", safetyUser.getAvatarUrl());
        map.put("gender", safetyUser.getGender());
        map.put("phone", safetyUser.getPhone());
        map.put("email", safetyUser.getEmail());
        map.put("userRole", safetyUser.getUserRole());
        map.put("tags", safetyUser.getTags());
        map.put("userStatus", safetyUser.getUserStatus());
        return map;
    }

    @Override
    public long userRegister(String userAccount, String userPassword, String checkPassword, String code){
        // 1. 校验
        if(StringUtils.isAnyBlank(userAccount, userPassword, checkPassword, code)){
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "参数为空");
        }
        if(userAccount.length() < 4){
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "用户账号过短");
        }
        if(userPassword.length() < 8 || checkPassword.length() < 8){
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "用户密码过短");
        }
        // 账户不能包含特殊字符
        Matcher matcher = PATTERN.matcher(userAccount);
        if(matcher.find()){
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "账号包含特殊字符");
        }

        // 密码和校验密码相同
        if(!userPassword.equals(checkPassword)){
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "密码不一致");
        }
        // 账户不能重复
        QueryWrapper<User> queryWrapper = new QueryWrapper<>();
        queryWrapper.eq("userAccount", userAccount);
        long count = userMapper.selectCount(queryWrapper);
        if(count > 0){
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "账号重复");
        }
        //校验验证码
        String verityCode = (String) redisTemplate.opsForValue().get(UserConstant.VERIFY_CODE_KEY);
        if(!code.equals(verityCode)){
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "验证码错误");
        }
        // 2. 加密
        String encryptPassword = DigestUtils.md5DigestAsHex((SALT + userPassword).getBytes());
        // 3. 插入数据
        User user = new User();
        user.setUserAccount(userAccount);
        user.setUserPassword(encryptPassword);
        boolean saveResult = this.save(user);
        if(!saveResult){
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "注册失败");
        }
        return user.getId();
    }

    @Override
    public User userLogin(String userAccount, String userPassword, HttpServletRequest request){
        // 1. 校验
        if(StringUtils.isAnyBlank(userAccount, userPassword)){
            return null;
        }
        if(userAccount.length() < 4){
            return null;
        }
        if(userPassword.length() < 8){
            return null;
        }
        // 账户不能包含特殊字符
        Matcher matcher = PATTERN.matcher(userAccount);
        if(matcher.find()){
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "账号包含特殊字符");
        }
        // 2. 加密
        String encryptPassword = DigestUtils.md5DigestAsHex((SALT + userPassword).getBytes());
        // 查询用户是否存在
        QueryWrapper<User> queryWrapper = new QueryWrapper<>();
        queryWrapper.eq("userAccount", userAccount);
        queryWrapper.eq("userPassword", encryptPassword);
        User user = userMapper.selectOne(queryWrapper);
        // 用户不存在
        if(user == null){
            log.info("user login failed, userAccount cannot match userPassword");
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "用户不存在或密码错误");
        }
        // 校验用户是否被禁用
        if(!Objects.equals(user.getUserStatus(), UserConstant.NORMAL_STATUS)){
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "用户已被封禁");
        }
        // 3. 用户脱敏
        User safetyUser = getSafetyUser(user);
        // 4. 记录用户的登录态
        request.getSession().setAttribute(USER_LOGIN_STATE, safetyUser.getId());
        //5.用Hash存储用户信息而非Spring session用的String
        String key = RedisConstant.USER_LOGIN_DATA + safetyUser.getId();
        Map<String,Object> map = putUserHash(safetyUser);
        redisTemplate.opsForHash().putAll(key, map);
        //有效期一天
        redisTemplate.expire(key, RedisConstant.USER_LOGIN_EXPIRE_TIME);
        return safetyUser;
    }

    /**
     * 用户脱敏
     *
     * @param originUser
     * @return
     */
    @Override
    public User getSafetyUser(User originUser){
        if(originUser == null){
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        User safetyUser = new User();
        safetyUser.setId(originUser.getId());
        safetyUser.setUsername(originUser.getUsername());
        safetyUser.setUserAccount(originUser.getUserAccount());
        safetyUser.setAvatarUrl(originUser.getAvatarUrl());
        safetyUser.setGender(originUser.getGender());
        safetyUser.setPhone(originUser.getPhone());
        safetyUser.setEmail(originUser.getEmail());
        safetyUser.setUserRole(originUser.getUserRole());
        safetyUser.setUserStatus(originUser.getUserStatus());
        safetyUser.setCreateTime(originUser.getCreateTime());
        safetyUser.setTags(originUser.getTags());
        return safetyUser;
    }

    /**
     * 用户注销
     *
     * @param request
     */
    @Override
    public int userLogout(HttpServletRequest request){
        // 移除登录态
        request.getSession().removeAttribute(USER_LOGIN_STATE);
        return 1;
    }

    /**
     * 根据标签搜索用户（内存过滤）
     *
     * @param tagNameList 用户要拥有的标签
     * @return
     */
    @Override
    public List<User> searchUsersByTags(List<String> tagNameList){
        if(CollectionUtils.isEmpty(tagNameList)){
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        // 1. 先查询所有用户
        QueryWrapper<User> queryWrapper = new QueryWrapper<>();
        List<User> userList = userMapper.selectList(queryWrapper);
        Gson gson = new Gson();
        // 2. 在内存中判断是否包含要求的标签
        return userList.stream().filter(user -> {
            String tagsStr = user.getTags();
            Set<String> tempTagNameSet = gson.fromJson(tagsStr, new TypeToken<Set<String>>(){
            }.getType());
            tempTagNameSet = Optional.ofNullable(tempTagNameSet).orElse(new HashSet<>());
            for(String tagName : tagNameList){
                if(!tempTagNameSet.contains(tagName)){
                    return false;
                }
            }
            return true;
        }).map(this::getSafetyUser).collect(Collectors.toList());
    }

    /**
     * 通过配置update-strategy: not_empty，非空才更新
     *
     * @param user
     * @param loginUser
     * @return
     */
    @Override
    public int updateUser(User user, User loginUser){
        long userId = user.getId();
        if(userId <= 0){
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        //todo user为空的字段不执行更新，(已通过配置实现)

        // 如果是管理员，允许更新任意用户
        // 如果不是管理员，只允许更新当前（自己的）信息
        if(!isAdmin(loginUser) && userId != loginUser.getId()){
            throw new BusinessException(ErrorCode.NO_AUTH);
        }
        User oldUser = userMapper.selectById(userId);
        if(oldUser == null){
            throw new BusinessException(ErrorCode.NULL_ERROR);
        }
        return userMapper.updateById(user);
    }

    /**
     * 获取当前登录用户(分布式锁)
     *
     * @param request
     * @return
     */
    @Override
    public User getLoginUser(HttpServletRequest request){
        if(request == null){
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        Object userObj = request.getSession().getAttribute(USER_LOGIN_STATE);
        if(userObj == null){
            throw new BusinessException(ErrorCode.NO_AUTH);
        }
        Long userId = (Long) userObj;
        String key = RedisConstant.USER_LOGIN_DATA + userId;
        //先读缓存
        Map<String,Object> userMap = redisTemplate.<String,Object>opsForHash().entries(key);
        // 空值缓存命中，直接认为不存在
        if(isNil(userMap)){
            throw new BusinessException(ErrorCode.NO_AUTH, "用户登录信息已过期");
        }
        // 如果获取到缓存，则续期（滑动过期，附加随机抖动）
        if(!CollectionUtils.isEmpty(userMap)){
            int jitterMinutes = ThreadLocalRandom.current().nextInt(RedisConstant.JITTER_MIN_MINUTES,
                    RedisConstant.JITTER_MAX_MINUTES + 1);
            redisTemplate.expire(key, RedisConstant.BASE_TTL.plusMinutes(jitterMinutes));
            // 将 Map 转换为 User 对象
            return convertMapToUser(userMap);
        }
        //缓存 miss：互斥重建
        RLock lock = redissonClient.getLock(RedisConstant.USER_LOGIN_LOCK + userId);
        try{
            // 只有一个线程能获取到锁
            if(lock.tryLock(100, 5000, TimeUnit.MILLISECONDS)){
                // 二次检查
                Map<String,Object> second = redisTemplate.<String,Object>opsForHash().entries(key);
                if(isNil(second)){
                    throw new BusinessException(ErrorCode.NO_AUTH, "用户不存在或已删除");
                }
                if(!CollectionUtils.isEmpty(second)){
                    int jitterMinutes = ThreadLocalRandom.current().nextInt(RedisConstant.JITTER_MIN_MINUTES,
                            RedisConstant.JITTER_MAX_MINUTES + 1);
                    redisTemplate.expire(key, RedisConstant.BASE_TTL.plusMinutes(jitterMinutes));
                    return convertMapToUser(second);
                }
                System.out.println("getLock: " + Thread.currentThread().getId());
                // 回源 DB
                User dbUser = userMapper.selectById(userId);
                if(dbUser == null){
                    // 写入空值缓存
                    redisTemplate.opsForHash().put(key, RedisConstant.NIL_FIELD, "1");
                    redisTemplate.expire(key, RedisConstant.NIL_TTL);
                    throw new BusinessException(ErrorCode.NO_AUTH, "用户不存在或已删除");
                }
                User safety = getSafetyUser(dbUser);
                Map<String,Object> map = putUserHash(safety);
                redisTemplate.opsForHash().putAll(key, map);
                int jitterMinutes = ThreadLocalRandom.current().nextInt(RedisConstant.JITTER_MIN_MINUTES,
                        RedisConstant.JITTER_MAX_MINUTES + 1);
                redisTemplate.expire(key, RedisConstant.BASE_TTL.plusMinutes(jitterMinutes));
                return safety;
            }else{
                // 未拿到锁：短暂等待再读缓存，减少击穿
                Thread.sleep(50L);
                Map<String,Object> retry = redisTemplate.<String,Object>opsForHash().entries(key);
                if(isNil(retry)){
                    throw new BusinessException(ErrorCode.NO_AUTH, "用户不存在或已删除");
                }
                if(!CollectionUtils.isEmpty(retry)){
                    int jitterMinutes = ThreadLocalRandom.current().nextInt(RedisConstant.JITTER_MIN_MINUTES,
                            RedisConstant.JITTER_MAX_MINUTES + 1);
                    redisTemplate.expire(key, RedisConstant.BASE_TTL.plusMinutes(jitterMinutes));
                    return convertMapToUser(retry);
                }
                // 仍未命中：回源直接返回（不回填），提高可用性
                User dbUser = userMapper.selectById(userId);
                if(dbUser == null){
                    // 写短期空值缓存，避免下一次继续穿透
                    redisTemplate.opsForHash().put(key, RedisConstant.NIL_FIELD, "1");
                    redisTemplate.expire(key, RedisConstant.NIL_TTL);
                    throw new BusinessException(ErrorCode.NO_AUTH, "用户不存在或已删除");
                }
                return getSafetyUser(dbUser);
            }
        }catch(InterruptedException e){
            Thread.currentThread().interrupt();  // 重新设置中断状态
            log.error("doLoginUserCacheRebuild error", e);
            // 降级：回源一次并返回
            User dbUser = userMapper.selectById(userId);
            if(dbUser == null){
                throw new BusinessException(ErrorCode.NO_AUTH, "用户不存在或已删除");
            }
            return getSafetyUser(dbUser);
        }finally{
            // 只能释放自己的锁
            if(lock.isHeldByCurrentThread()){
                System.out.println("unLock: " + Thread.currentThread().getId());
                lock.unlock();
            }
        }
    }

    /**
     * 判断是否空值命中
     *
     * @param hash
     * @return
     */
    private boolean isNil(Map<String,Object> hash){
        if(CollectionUtils.isEmpty(hash)) return false;
        Object v = hash.get(RedisConstant.NIL_FIELD);
        return v != null && "1".equals(String.valueOf(v));
    }

    /**
     * 将 Map 转换为 User 对象
     *
     * @param userMap
     * @return
     */
    private User convertMapToUser(Map<String,Object> userMap){
        Map<String,Object> map = new HashMap<>(userMap);
        User user = BeanUtil.toBean(map, User.class);
        return getSafetyUser(user);
    }

    /**
     * 是否为管理员
     *
     * @param request
     * @return
     */
    @Override
    public boolean isAdmin(HttpServletRequest request){
        // 仅管理员可查询
        User user = getLoginUser(request);
        return user != null && user.getUserRole() == UserConstant.ADMIN_ROLE;
    }

    /**
     * 是否为管理员
     *
     * @param loginUser
     * @return
     */
    @Override
    public boolean isAdmin(User loginUser){
        return loginUser != null && loginUser.getUserRole() == UserConstant.ADMIN_ROLE;
    }

    @Override
    public List<User> matchUsers(long num, User loginUser){
        StopWatch stopWatch = new StopWatch();
        stopWatch.start();
        System.out.println(">>>>>>>>running");
        //todo 开发一个优先队列版本(已完成)
        QueryWrapper<User> queryWrapper = new QueryWrapper<>();
        queryWrapper.select("id", "tags");
        queryWrapper.isNotNull("tags");
        List<User> userList = this.list(queryWrapper);
        String tags = loginUser.getTags();
        Gson gson = new Gson();
        List<String> tagList = gson.fromJson(tags, new TypeToken<List<String>>(){
        }.getType());
        // 用户列表的下标 => 相似度
        List<Pair<User,Long>> list = new ArrayList<>();
        // 依次计算所有用户和当前用户的相似度
        for(User user : userList){
            String userTags = user.getTags();
            // 无标签或者为当前用户自己
            if(StringUtils.isBlank(userTags) || user.getId() == loginUser.getId()){
                continue;
            }
            List<String> userTagList = gson.fromJson(userTags, new TypeToken<List<String>>(){
            }.getType());
            // 计算分数
            long distance = AlgorithmUtils.minDistance(tagList, userTagList);
            list.add(new Pair<>(user, distance));
        }
        // 按编辑距离由小到大排序
        List<Pair<User,Long>> topUserPairList = list.stream().sorted((a, b) -> (int) (a.getValue() - b.getValue()))
                                                    .limit(num).collect(Collectors.toList());
        // 原本顺序的 userId 列表
        List<Long> userIdList = topUserPairList.stream().map(pair -> pair.getKey().getId())
                                               .collect(Collectors.toList());
        QueryWrapper<User> userQueryWrapper = new QueryWrapper<>();
        userQueryWrapper.in("id", userIdList);
        // 1, 3, 2
        // User1、User2、User3
        // 1 => User1, 2 => User2, 3 => User3
        Map<Long,List<User>> userIdUserListMap = this.list(userQueryWrapper).stream().map(this::getSafetyUser).collect(
                Collectors.groupingBy(User::getId));
        List<User> finalUserList = new ArrayList<>();
        for(Long userId : userIdList){
            finalUserList.add(userIdUserListMap.get(userId).get(0));
        }
        stopWatch.stop();
        System.out.println(">>>>本次用时"+stopWatch.getTotalTimeMillis());
        return finalUserList;
    }

    /**
     * 根据标签搜索用户（SQL 查询版）
     *
     * @param tagNameList 用户要拥有的标签
     * @return
     */
    @Deprecated
    private List<User> searchUsersByTagsBySQL(List<String> tagNameList){
        if(CollectionUtils.isEmpty(tagNameList)){
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        QueryWrapper<User> queryWrapper = new QueryWrapper<>();
        // 拼接 and 查询
        // like '%Java%' and like '%Python%'
        for(String tagName : tagNameList){
            queryWrapper = queryWrapper.like("tags", tagName);
        }
        List<User> userList = userMapper.selectList(queryWrapper);
        return userList.stream().map(this::getSafetyUser).collect(Collectors.toList());
    }


    /**
     * 匹配用户（优先队列内存优化版）
     *
     * @param num
     * @param loginUser
     * @return
     */
    @Deprecated
    @Override
    public List<User> matchUsersPlus(long num, User loginUser){
        StopWatch stopWatch = new StopWatch();
        stopWatch.start();
        System.out.println(">>>>>>>>running");
        QueryWrapper<User> queryWrapper = new QueryWrapper<>();
        queryWrapper.select("id", "tags");
        queryWrapper.isNotNull("tags");
        List<User> userList = this.list(queryWrapper);
        String tags = loginUser.getTags();
        Gson gson = new Gson();
        List<String> tagList = gson.fromJson(tags, new TypeToken<List<String>>(){
        }.getType());
        // 用户列表的下标 => 相似度
        // 使用大顶堆，容量为 num，堆顶是相似度最低的（距离最大的）
        PriorityQueue<Pair<User,Long>> minHeap = new PriorityQueue<>((int) num,
                (a, b) -> Long.compare(b.getValue(), a.getValue())
                // 大顶堆：距离大的在堆顶
        );
        // 依次计算所有用户和当前用户的相似度
        for(User user : userList){
            String userTags = user.getTags();
            // 无标签或者为当前用户自己
            if(StringUtils.isBlank(userTags) || user.getId() == loginUser.getId()){
                continue;
            }

            List<String> userTagList = gson.fromJson(userTags, new TypeToken<List<String>>(){
            }.getType());
            // 计算分数
            long distance = AlgorithmUtils.minDistance(tagList, userTagList);

            if(minHeap.size() < num){
                // 堆未满，直接添加
                minHeap.offer(new Pair<>(user, distance));
            }else if(minHeap.peek() != null && distance < minHeap.peek().getValue()){
                // 当前用户比堆顶更相似（距离更小），替换堆顶
                minHeap.poll();
                minHeap.offer(new Pair<>(user, distance));
            }
            // 否则当前用户相似度不够，直接跳过
        }
        // 从堆中取出结果并按距离从小到大排序
        List<Pair<User,Long>> topUserPairList = new ArrayList<>(minHeap);
        topUserPairList.sort((a, b) -> Long.compare(a.getValue(), b.getValue()));

        // 转换为ID
        List<Long> userIdList = topUserPairList.stream().map(pair -> pair.getKey().getId())
                                               .collect(Collectors.toList());
        if(userIdList.isEmpty()){
            return Collections.emptyList();
        }
        QueryWrapper<User> userQueryWrapper = new QueryWrapper<>();
        userQueryWrapper.in("id", userIdList);
        Map<Long,User> userIdUserMap = this.list(userQueryWrapper).stream().map(this::getSafetyUser)
                                           .collect(Collectors.toMap(User::getId, user -> user));

        // 按原始相似度顺序返回
        List<User> finalUserList = new ArrayList<>();
        for(Long userId : userIdList){
            User user = userIdUserMap.get(userId);
            if(user != null){
                finalUserList.add(user);
            }
        }
        stopWatch.stop();
        System.out.println(">>>>本次用时" + stopWatch.getTotalTimeMillis());
        return finalUserList;

    }
}




