using System;

namespace UnityEngine.Experimental.UIElements;

public struct ScheduleBuilder
{
	private readonly ScheduledItem m_ScheduledItem;

	internal ScheduleBuilder(ScheduledItem scheduledItem)
	{
		m_ScheduledItem = scheduledItem;
	}

	public ScheduleBuilder StartingIn(long delay)
	{
		if (m_ScheduledItem != null)
		{
			m_ScheduledItem.delay = delay;
		}
		return this;
	}

	public ScheduleBuilder Every(long interval)
	{
		if (m_ScheduledItem != null)
		{
			m_ScheduledItem.interval = interval;
		}
		return this;
	}

	public ScheduleBuilder Until(Func<bool> condition)
	{
		if (m_ScheduledItem != null)
		{
			ScheduledItem scheduledItem = m_ScheduledItem;
			scheduledItem.timerUpdateStopCondition = (Func<bool>)Delegate.Combine(scheduledItem.timerUpdateStopCondition, condition);
		}
		return this;
	}
}
