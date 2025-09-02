package com.xiaoxin.youyu.service;

import com.xiaoxin.youyu.model.domain.User;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.util.StopWatch;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;

/**
 * 导入用户测试
 */
@SpringBootTest
public class InsertUsersTest{

    @Resource
    private UserService userService;

    private ExecutorService executorService = new ThreadPoolExecutor(40,
            1000,
            10000,
            TimeUnit.MINUTES,
            new ArrayBlockingQueue<>(10000));

    /**
     * 批量插入用户(10w条11s7)
     */
    @Test
    public void doInsertUsers(){
        StopWatch stopWatch = new StopWatch();
        System.out.println(">>>>>>>>running");
        stopWatch.start();
        final int INSERT_NUM = 100000;
        List<User> userList = new ArrayList<>();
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
            userList.add(user);
        }
        // 20 秒 10 万条
        userService.saveBatch(userList, 10000);
        stopWatch.stop();
        System.out.println(">>>>本次用时" + stopWatch.getTotalTimeMillis());
    }

    /**
     * 并发批量插入用户(50w条13s8)
     */
    @Test
    public void doConcurrencyInsertUsers(){
        StopWatch stopWatch = new StopWatch();
        System.out.println(">>>>>>>>running");
        stopWatch.start();
        int batchSize = 5000;
        int j = 0;
        List<CompletableFuture<Void>> futureList = new ArrayList<>();
        for(int i = 0; i < 100; i++){
            List<User> userList = new ArrayList<>();
            while(true){
                j++;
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
                userList.add(user);
                if(j % batchSize == 0){
                    break;
                }
            }
            // 异步执行
            CompletableFuture<Void> future = CompletableFuture.runAsync(() -> {
                System.out.println("threadName: " + Thread.currentThread().getName());
                userService.saveBatch(userList, batchSize);
            }, executorService);
            futureList.add(future);
        }
        CompletableFuture.allOf(futureList.toArray(new CompletableFuture[]{})).join();
        stopWatch.stop();
        System.out.println(">>>>本次用时" + stopWatch.getTotalTimeMillis());
    }
}
