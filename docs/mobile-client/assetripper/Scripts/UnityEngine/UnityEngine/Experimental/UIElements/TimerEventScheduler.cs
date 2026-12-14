using System;
using System.Collections.Generic;

namespace UnityEngine.Experimental.UIElements;

internal class TimerEventScheduler : IScheduler
{
	private readonly List<ScheduledItem> m_ScheduledItems = new List<ScheduledItem>();

	private bool m_TransactionMode;

	private readonly List<ScheduledItem> m_ScheduleTansactions = new List<ScheduledItem>();

	private readonly List<Action<TimerState>> m_UnscheduleTransactions = new List<Action<TimerState>>();

	private void Schedule(ScheduledItem scheduleItem)
	{
		if (m_ScheduledItems.Contains(scheduleItem))
		{
			Debug.LogError(string.Concat("Cannot schedule function ", scheduleItem.timerUpdateEvent, " more than once"));
		}
		else
		{
			m_ScheduledItems.Add(scheduleItem);
		}
	}

	public ScheduleBuilder Schedule(Action<TimerState> timerUpdateEvent, IEventHandler handler)
	{
		ScheduledItem scheduledItem = new ScheduledItem(timerUpdateEvent, handler);
		if (m_TransactionMode)
		{
			m_ScheduleTansactions.Add(scheduledItem);
		}
		else
		{
			Schedule(scheduledItem);
		}
		return new ScheduleBuilder(scheduledItem);
	}

	public void Unschedule(Action<TimerState> timerUpdateEvent)
	{
		if (m_TransactionMode)
		{
			m_UnscheduleTransactions.Add(timerUpdateEvent);
			return;
		}
		ScheduledItem scheduledItem = m_ScheduledItems.Find((ScheduledItem t) => t.timerUpdateEvent == timerUpdateEvent);
		if (scheduledItem != null)
		{
			m_ScheduledItems.Remove(scheduledItem);
		}
		else
		{
			Debug.LogError("Cannot unschedule unknown scheduled function " + timerUpdateEvent);
		}
	}

	public void UpdateScheduledEvents()
	{
		try
		{
			m_TransactionMode = true;
			long num = (long)(Time.realtimeSinceStartup * 1000f);
			for (int i = 0; i < m_ScheduledItems.Count; i++)
			{
				ScheduledItem scheduledItem = m_ScheduledItems[i];
				if (scheduledItem.handler.panel == null)
				{
					Debug.Log(string.Concat("Will unschedule action of ", scheduledItem.handler, " because it has no panel"));
					Unschedule(scheduledItem.timerUpdateEvent);
				}
				else
				{
					if (!scheduledItem.IsUpdatable())
					{
						continue;
					}
					TimerState obj = new TimerState
					{
						start = scheduledItem.start,
						now = num
					};
					if (num - scheduledItem.delay > scheduledItem.start)
					{
						if (scheduledItem.timerUpdateEvent != null)
						{
							scheduledItem.timerUpdateEvent(obj);
						}
						scheduledItem.start = num;
						scheduledItem.delay = scheduledItem.interval;
						if (scheduledItem.timerUpdateStopCondition != null && scheduledItem.timerUpdateStopCondition())
						{
							Unschedule(scheduledItem.timerUpdateEvent);
						}
					}
				}
			}
		}
		finally
		{
			m_TransactionMode = false;
			for (int j = 0; j < m_UnscheduleTransactions.Count; j++)
			{
				Unschedule(m_UnscheduleTransactions[j]);
			}
			m_UnscheduleTransactions.Clear();
			for (int k = 0; k < m_ScheduleTansactions.Count; k++)
			{
				Schedule(m_ScheduleTansactions[k]);
			}
			m_ScheduleTansactions.Clear();
		}
	}
}
