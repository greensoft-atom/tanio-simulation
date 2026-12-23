package io.tanio.player.admin.application;

import io.tanio.common.admin.AdminAudit;
import io.tanio.common.admin.AdminCall;
import io.tanio.common.data.Transactions;
import io.tanio.common.web.PageQuery;
import io.tanio.common.web.PageResponse;
import io.tanio.player.liveops.application.CampaignInfo;
import io.tanio.player.liveops.application.CampaignService;
import io.tanio.player.liveops.application.CampaignService.CampaignChange;
import io.tanio.player.liveops.application.NewsInfo;
import io.tanio.player.liveops.application.NewsService;
import io.tanio.player.liveops.application.NewsService.NewsChange;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** What an admin can do with gift campaigns and news. Nothing is deleted: a campaign is switched off, a news item goes back to DRAFT. */
@Service
@RequiredArgsConstructor
public class AdminContentService {

    private static final String CAMPAIGN = "CAMPAIGN";
    private static final String NEWS = "NEWS";

    private final CampaignService campaigns;
    private final NewsService news;
    private final AdminAudit audit;
    private final Transactions transactions;

    public List<CampaignInfo> campaigns() {
        return campaigns.all();
    }

    public CampaignInfo createCampaign(AdminCall by, CampaignChange wanted) {
        return transactions.run(() -> {
            CampaignInfo campaign = campaigns.create(wanted);
            audit.write(by, "CAMPAIGN_CREATE", CAMPAIGN, campaign.getId(), "new", campaign);
            return campaign;
        });
    }

    public CampaignInfo changeCampaign(AdminCall by, Long id, CampaignChange wanted) {
        return transactions.run(() -> {
            CampaignInfo old = campaigns.get(id);
            CampaignInfo campaign = campaigns.change(id, wanted);
            audit.write(by, "CAMPAIGN_CHANGE", CAMPAIGN, id, "old", old, "new", campaign);
            return campaign;
        });
    }

    public PageResponse<NewsInfo> news(PageQuery page) {
        return news.history(page);
    }

    public NewsInfo newsItem(Long id) {
        return news.get(id);
    }

    public NewsInfo createNews(AdminCall by, NewsChange wanted) {
        NewsInfo created = transactions.run(() -> {
            NewsInfo item = news.create(by.getAdminId(), wanted);
            audit.write(by, "NEWS_CREATE", NEWS, item.getId(), "new", item);
            return item;
        });
        news.readAgain();
        return created;
    }

    public NewsInfo changeNews(AdminCall by, Long id, NewsChange wanted) {
        NewsInfo changed = transactions.run(() -> {
            NewsInfo old = news.get(id);
            NewsInfo item = news.change(id, wanted);
            audit.write(by, "NEWS_CHANGE", NEWS, id, "old", old, "new", item);
            return item;
        });
        news.readAgain();
        return changed;
    }
}
