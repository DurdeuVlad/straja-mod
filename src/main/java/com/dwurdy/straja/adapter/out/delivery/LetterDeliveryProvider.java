package com.dwurdy.straja.adapter.out.delivery;

import com.dwurdy.straja.application.port.out.DeliveryProvider;
import com.dwurdy.straja.application.port.out.PlayerGateway;
import com.dwurdy.straja.application.service.LetterService;
import com.dwurdy.straja.domain.model.ItemSpec;
import java.util.List;
import java.util.function.Supplier;

/** Mail without the Envelope mod: letters arrive as books through the Straja post. */
public final class LetterDeliveryProvider implements DeliveryProvider {
    private final Supplier<LetterService> letters;

    public LetterDeliveryProvider(Supplier<LetterService> letters) {
        this.letters = letters;
    }

    @Override public boolean available() {
        return true;
    }

    @Override public Outcome sendLetter(PlayerGateway sender, String recipientName, String subject, String body) {
        boolean delivered = letters.get().sendText(sender, recipientName, subject, body);
        return new Outcome(delivered ? Mode.DELIVERED : Mode.PENDING_MAILBOX, subject == null ? "" : subject);
    }

    /**
     * The label is the letter inside the package. The only contents Straja
     * packs are Envelope's own paper, which does not exist without that mod.
     */
    @Override public Outcome sendPackage(PlayerGateway sender, String recipientName,
                                         List<ItemSpec> contents, String label) {
        return sendLetter(sender, recipientName, null, label);
    }
}
