using System;
using System.Diagnostics;
using System.Threading;

namespace VoxelBusters.Utility
{
	public class EditorScheduler
	{
		public delegate void CallbackFunction();

		[DebuggerBrowsable(DebuggerBrowsableState.Never)]
		private static CallbackFunction ScheduleUpdate__BackingField;

		public static event CallbackFunction ScheduleUpdate
		{
			add
			{
				CallbackFunction callbackFunction = ScheduleUpdate__BackingField;
				CallbackFunction callbackFunction2;
				do
				{
					callbackFunction2 = callbackFunction;
					callbackFunction = Interlocked.CompareExchange(ref ScheduleUpdate__BackingField, (CallbackFunction)Delegate.Combine(callbackFunction2, value), callbackFunction);
				}
				while ((object)callbackFunction != callbackFunction2);
			}
			remove
			{
				CallbackFunction callbackFunction = ScheduleUpdate__BackingField;
				CallbackFunction callbackFunction2;
				do
				{
					callbackFunction2 = callbackFunction;
					callbackFunction = Interlocked.CompareExchange(ref ScheduleUpdate__BackingField, (CallbackFunction)Delegate.Remove(callbackFunction2, value), callbackFunction);
				}
				while ((object)callbackFunction != callbackFunction2);
			}
		}

		static EditorScheduler()
		{
		}

		private static void Update()
		{
			if (ScheduleUpdate__BackingField == null)
			{
				return;
			}
			Delegate[] invocationList = ScheduleUpdate__BackingField.GetInvocationList();
			int num = invocationList.Length;
			for (int i = 0; i < num; i++)
			{
				if ((object)invocationList[i] != null)
				{
					invocationList[i].Method.Invoke(null, null);
				}
			}
		}
	}
}
