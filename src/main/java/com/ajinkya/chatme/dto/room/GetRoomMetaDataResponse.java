package com.ajinkya.chatme.dto.room;

import com.ajinkya.chatme.dto.userInfo.User;
import lombok.*;

import java.util.List;

@Getter
@Setter
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class GetRoomMetaDataResponse {
    private List<User> roomMemberList;
}
