package com.xiaoxin.youyu.model.request;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;

/**
 * 用户注册请求体
 *
 * 
 */
@Data
@Schema(description = "用户注册请求体")
public class UserRegisterRequest implements Serializable {
    private static final long serialVersionUID = 3191241716373120793L;

    @Schema(description = "用户账户")
    private String userAccount;

    @Schema(description = "用户密码")
    private String userPassword;

    @Schema(description = "再次输入的密码")
    private String checkPassword;

    @Schema(description = "验证码")
    private String Code;
}
