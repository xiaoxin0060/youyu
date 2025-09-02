package com.xiaoxin.youyu.once.importuser;

import com.xiaoxin.youyu.mapper.UserMapper;
import com.xiaoxin.youyu.model.domain.User;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;
import org.springframework.util.StopWatch;

/**
 * 导入用户任务
 */
@Component
public class InsertUsers{

    @Resource
    private UserMapper userMapper;

    /**
     * 批量插入用户
     */
//    @Scheduled(initialDelay = 5000, fixedRate = Long.MAX_VALUE)
    public void doInsertUsers(){
        StopWatch stopWatch = new StopWatch();
        System.out.println(">>>>>>>>running");
        stopWatch.start();
        final int INSERT_NUM = 1000;
        for(int i = 0; i < INSERT_NUM; i++){
            User user = new User();
            user.setUsername("假91");
            user.setUserAccount("fake91");
            user.setAvatarUrl("https://avatars.githubusercontent.com/u/165020570?v=4");
            user.setGender(0);
            user.setUserPassword("12345678");
            user.setPhone("919191");
            user.setEmail("91@madou.com");
            user.setTags("[]");
            user.setUserStatus(0);
            user.setUserRole(0);
            userMapper.insert(user);
        }
        stopWatch.stop();
        System.out.println(">>>>本次用时"+stopWatch.getTotalTimeMillis());
    }
}
