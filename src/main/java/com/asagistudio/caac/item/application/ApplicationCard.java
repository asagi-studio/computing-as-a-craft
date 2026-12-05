package com.asagistudio.caac.item.application;

import com.asagistudio.caac.network.service.Service;

/** An item that, installed in a PC card slot, runs a {@link Service} on that application port. */
public interface ApplicationCard {
    Service service();
}
