package com.grx.exclusive.ipc;

interface IResolutionService {
    String execute(String operation, String value) = 1;
    void destroy() = 16777114;
}
