package com.grx.exclusive.ipc;

interface IInputInjector {
    void injectTouch(int action, float x, float y, long downTime, long eventTime);
    void injectTouchSync(int action, float x, float y, long downTime, long eventTime);
    void destroy();
}
