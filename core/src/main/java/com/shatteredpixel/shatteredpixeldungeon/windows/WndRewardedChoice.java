package com.shatteredpixel.shatteredpixeldungeon.windows;

import com.shatteredpixel.shatteredpixeldungeon.Chrome;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.shatteredpixel.shatteredpixeldungeon.scenes.PixelScene;
import com.shatteredpixel.shatteredpixeldungeon.services.RewardedAds;
import com.shatteredpixel.shatteredpixeldungeon.ui.RenderedTextBlock;
import com.shatteredpixel.shatteredpixeldungeon.ui.StyledButton;
import com.shatteredpixel.shatteredpixeldungeon.ui.Window;
import com.watabou.noosa.Image;

public class WndRewardedChoice extends Window {

    private final Runnable reward;
    private final Runnable decline;
    private final StyledButton watch;
    private final StyledButton skip;
    private final RenderedTextBlock status;
    private boolean waiting;
    private boolean settled;

    public WndRewardedChoice(Image icon, String offer, Runnable reward, Runnable decline) {
        this(icon, offer, reward, decline, null);
    }

    public WndRewardedChoice(Image icon, String offer, Runnable reward, Runnable decline, String starterLabel) {
        this.reward = reward;
        this.decline = decline;
        int width = PixelScene.landscape() ? 144 : 120;

        IconTitle title = new IconTitle(icon, Messages.get(this, offer + "_title"));
        title.setRect(0, 0, width, 0);
        add(title);

        String explanation = starterLabel == null ? Messages.get(this, offer + "_body")
                : Messages.get(this, "starter_body", starterLabel);
        RenderedTextBlock body = PixelScene.renderTextBlock(explanation, 7);
        body.maxWidth(width);
        body.setPos(0, title.bottom() + 4);
        add(body);

        status = PixelScene.renderTextBlock(6);
        status.maxWidth(width);
        status.setPos(0, body.bottom() + 4);
        status.hardlight(0xD9BD86);
        add(status);

        watch = new StyledButton(Chrome.Type.GREY_BUTTON_TR, Messages.get(this, offer + "_watch")) {
            @Override
            protected void onClick() {
                startAd();
            }
        };
        watch.textColor(TITLE_COLOR);
        watch.setRect(0, status.top() + 22, width, 22);
        add(watch);

        skip = new StyledButton(Chrome.Type.GREY_BUTTON_TR, Messages.get(this, offer + "_skip")) {
            @Override
            protected void onClick() {
                onBackPressed();
            }
        };
        skip.setRect(0, watch.bottom() + 4, width, 22);
        add(skip);
        resize(width, (int) skip.bottom());
    }

    private void startAd() {
        if (waiting || settled) return;
        waiting = true;
        watch.enable(false);
        skip.enable(false);
        status.text(Messages.get(this, "loading"));
        RewardedAds.show(this::finishAd);
    }

    private void finishAd(RewardedAds.Result result) {
        if (settled || parent == null || !waiting) return;
        waiting = false;
        if (result == RewardedAds.Result.COMPLETED) {
            settled = true;
            hide();
            reward.run();
        } else {
            watch.enable(true);
            skip.enable(true);
            status.text(Messages.get(this,
                    result == RewardedAds.Result.CLOSED_EARLY ? "early_close" : "unavailable"));
        }
    }

    @Override
    public void onBackPressed() {
        if (waiting || settled) return;
        settled = true;
        hide();
        decline.run();
    }
}
