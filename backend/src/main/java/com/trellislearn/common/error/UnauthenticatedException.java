package com.trellislearn.common.error;

public class UnauthenticatedException extends ApiException {

    public UnauthenticatedException() {
        super(ErrorCode.UNAUTHENTICATED, "未认证或会话已失效");
    }
}
