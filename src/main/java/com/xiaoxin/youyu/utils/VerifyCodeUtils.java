package com.xiaoxin.youyu.utils;

import java.util.Random;

public class VerifyCodeUtils{
    public static String generateVerifyCode(int verifySize){
        StringBuilder stringBuilder = new StringBuilder();
        Random random = new Random();
        for (int i = 0; i < verifySize; i++)
        {
            stringBuilder.append(random.nextInt(10));
        }
        return stringBuilder.toString();
    }
}
