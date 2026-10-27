package com.dozor.wmotiondetector.motiondetector.Mediator;

import com.dozor.wmotiondetector.motiondetector.Detector.CamearaProps;

public interface IGetCameraProp {
    void SendCameraProp(String msgId, String prop);
    CamearaProps GetCameraProps(String prop);
}

