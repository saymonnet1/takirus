package com.takirus.wmotiondetector.motiondetector.Mediator;

import com.takirus.wmotiondetector.motiondetector.Detector.CamearaProps;

public interface IGetCameraProp {
    void SendCameraProp(String msgId, String prop);
    CamearaProps GetCameraProps(String prop);
}

